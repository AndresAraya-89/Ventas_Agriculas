package com.calculosventas.core

import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.time.LocalDateTime
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Lo que se guarda del PIN de la administración (tabla seguridad, una sola fila).
 * El PIN y la respuesta nunca se guardan en texto legible: solo su huella PBKDF2 con sal (RNF-09).
 */
data class EstadoSeguridad(
    val pinHash: String,
    val pinSal: String,
    val pregunta: String,
    val respuestaHash: String,
    val respuestaSal: String,
    val intentosFallidos: Int = 0,
    val bloqueadoHasta: LocalDateTime? = null,
)

/** Resultado de un intento de entrar a la administración. */
sealed interface Acceso {
    data object Correcto : Acceso
    data class Incorrecto(val quedan: Int) : Acceso
    data class Bloqueado(val hasta: LocalDateTime) : Acceso
}

/** PIN de 4 dígitos, pregunta de seguridad y bloqueo por intentos (RF-43 a RF-45, RN-19). */
object Seguridad {
    const val DIGITOS = 4
    const val MAX_FALLOS = 5
    val BLOQUEO: Duration = Duration.ofMinutes(5)
    private const val ITERACIONES = 20_000

    /** Banco de preguntas: respuestas que el productor no olvida y que en la zona casi nadie sabe. */
    val PREGUNTAS = listOf(
        "¿Cómo se llamaba su primer perro, caballo o vaca?",
        "¿Cuál era el apodo de su abuelo o de su abuela?",
        "¿Cómo se llamaba su primer maestro o maestra de escuela?",
        "¿Cuál era su comida favorita de niño?",
        "¿Cuál es el segundo apellido de su mejor amigo de la infancia?",
        "¿En qué lugar trabajó por primera vez?",
    )

    fun pinValido(pin: String): Boolean = pin.length == DIGITOS && pin.all { it in '0'..'9' }

    fun nuevaSal(): String = ByteArray(16).also { SecureRandom().nextBytes(it) }.let { Base64.getEncoder().encodeToString(it) }

    /** Huella PBKDF2-HMAC-SHA256 del texto; la respuesta se normaliza antes (RN-19). */
    fun huella(texto: String, sal: String): String {
        val spec = PBEKeySpec(texto.toCharArray(), Base64.getDecoder().decode(sal), ITERACIONES, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return Base64.getEncoder().encodeToString(bytes)
    }

    private fun igual(texto: String, sal: String, guardada: String): Boolean =
        MessageDigest.isEqual(huella(texto, sal).toByteArray(), guardada.toByteArray())

    /** Crea el estado con el PIN y la pregunta (primera vez, o al cambiarlos). */
    fun crear(pin: String, pregunta: String, respuesta: String): EstadoSeguridad {
        require(pinValido(pin)) { "El PIN debe tener 4 dígitos." }
        require(pregunta.isNotBlank() && normalizarTexto(respuesta).isNotEmpty()) { "Escriba la pregunta y la respuesta." }
        val salPin = nuevaSal()
        val salResp = nuevaSal()
        return EstadoSeguridad(huella(pin, salPin), salPin, pregunta.trim(), huella(normalizarTexto(respuesta), salResp), salResp)
    }

    /** Cambia solo el PIN (al recuperar con la pregunta); la pregunta y la respuesta se conservan. */
    fun conPinNuevo(e: EstadoSeguridad, pin: String): EstadoSeguridad {
        require(pinValido(pin)) { "El PIN debe tener 4 dígitos." }
        val sal = nuevaSal()
        return e.copy(pinHash = huella(pin, sal), pinSal = sal, intentosFallidos = 0, bloqueadoHasta = null)
    }

    fun bloqueado(e: EstadoSeguridad, ahora: LocalDateTime): Boolean = e.bloqueadoHasta?.isAfter(ahora) == true

    fun verificarPin(e: EstadoSeguridad, pin: String, ahora: LocalDateTime): Pair<Acceso, EstadoSeguridad> =
        verificar(e, ahora) { igual(pin, e.pinSal, e.pinHash) }

    fun verificarRespuesta(e: EstadoSeguridad, respuesta: String, ahora: LocalDateTime): Pair<Acceso, EstadoSeguridad> =
        verificar(e, ahora) { igual(normalizarTexto(respuesta), e.respuestaSal, e.respuestaHash) }

    /**
     * Los fallos del PIN y de la respuesta se suman. Al quinto seguido, se bloquea 5 minutos (RF-45).
     * Devuelve el resultado y el estado nuevo, que hay que guardar.
     */
    private fun verificar(e: EstadoSeguridad, ahora: LocalDateTime, correcto: () -> Boolean): Pair<Acceso, EstadoSeguridad> {
        if (bloqueado(e, ahora)) return Acceso.Bloqueado(e.bloqueadoHasta!!) to e
        if (correcto()) return Acceso.Correcto to e.copy(intentosFallidos = 0, bloqueadoHasta = null)
        val fallos = e.intentosFallidos + 1
        if (fallos >= MAX_FALLOS) {
            val hasta = ahora.plus(BLOQUEO)
            return Acceso.Bloqueado(hasta) to e.copy(intentosFallidos = 0, bloqueadoHasta = hasta)
        }
        return Acceso.Incorrecto(MAX_FALLOS - fallos) to e.copy(intentosFallidos = fallos, bloqueadoHasta = null)
    }
}
