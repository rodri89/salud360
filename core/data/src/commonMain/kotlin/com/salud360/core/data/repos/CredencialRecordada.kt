package com.salud360.core.data.repos

import co.touchlab.kermit.Logger
import com.salud360.core.model.auth.Credenciales
import eu.anifantakis.lib.ksafe.KSafe
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json

/**
 * Mail y contraseña de «Recordar contraseña». Siempre cifrados (nunca en `Settings`): la implementación de la app es
 * [CredencialRecordadaKSafe], que cada plataforma arma con `CredencialRecordadaDelSistema` y registra en su módulo de Koin.
 */
interface CredencialRecordada {
    suspend fun leer(): Credenciales?
    suspend fun guardar(credenciales: Credenciales)
    suspend fun borrar()
}

/**
 * [CredencialRecordada] sobre KSafe: cifrado AES-GCM con la clave del sistema (Keystore en Android, Keychain en iOS, una clave
 * WebCrypto no exportable en la web). Si el almacén falla (por ejemplo, una web sin `crypto.subtle`), no hay contraseña
 * recordada: se lee null y guardar no hace nada; el ingreso sigue igual.
 *
 * @param listo lo que hay que esperar antes de leer (en la web, `awaitCacheReady`: hasta entonces se leería el valor por defecto).
 */
class CredencialRecordadaKSafe(
    private val ksafe: KSafe,
    private val listo: suspend KSafe.() -> Unit = {},
) : CredencialRecordada {
    private val log = Logger.withTag("CredencialRecordada")

    override suspend fun leer(): Credenciales? = intentar(null) {
        ksafe.listo()
        ksafe.get(CLAVE, "").takeIf { it.isNotBlank() }?.let { Json.decodeFromString<Credenciales>(it) }
    }

    override suspend fun guardar(credenciales: Credenciales) = intentar(Unit) {
        ksafe.listo()
        ksafe.put(CLAVE, Json.encodeToString(credenciales))
    }

    override suspend fun borrar() = intentar(Unit) {
        ksafe.listo()
        ksafe.delete(CLAVE)
    }

    private suspend fun <T> intentar(siFalla: T, bloque: suspend () -> T): T = try {
        bloque()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        // Nunca el valor ni el mensaje completo: puede traer la contraseña.
        log.w { "no se pudo usar la contraseña recordada: ${e::class.simpleName}" }
        siFalla
    }

    internal companion object {
        /** Nombre del almacén de KSafe (minúsculas, dígitos y guiones bajos). */
        const val ARCHIVO = "salud360_credencial"
        private const val CLAVE = "credencial"
    }
}
