package com.salud360.core.data.repos

import com.salud360.core.model.auth.Credenciales
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/**
 * La implementación de verdad ([CredencialRecordadaKSafe] sobre KSafe) en la JVM, en un directorio temporal. La clave va por
 * software (`ksafe.jvm.keyVault=software`, en `core/data/build.gradle.kts`): el test no toca el llavero del sistema.
 * La contraseña es inventada.
 */
class CredencialRecordadaKSafeTest {
    private val directorio: File = Files.createTempDirectory("salud360-ksafe").toFile()

    @AfterTest
    fun limpiar() { directorio.deleteRecursively() }

    @Test
    fun guarda_lee_y_borra() = runBlocking {
        System.setProperty("ksafe.jvm.keyVault", "software")
        val credencial = CredencialRecordadaDelSistema(directorio)
        assertNull(credencial.leer())

        credencial.guardar(Credenciales("medico@ejemplo.test", "clave-de-prueba"))
        assertEquals(Credenciales("medico@ejemplo.test", "clave-de-prueba"), credencial.leer())

        // En el disco no queda la contraseña en claro.
        val enDisco = directorio.walkTopDown().filter { it.isFile }.map { it.readBytes().toString(Charsets.ISO_8859_1) }.joinToString()
        assertFalse(enDisco.contains("clave-de-prueba"), "la contraseña quedó en claro en el disco")

        credencial.borrar()
        assertNull(credencial.leer())
    }
}
