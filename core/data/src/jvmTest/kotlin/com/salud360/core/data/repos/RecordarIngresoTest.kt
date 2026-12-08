package com.salud360.core.data.repos

import com.salud360.core.data.admin.AlmacenDeTexto
import com.salud360.core.model.auth.Credenciales
import com.salud360.core.model.auth.Sesion
import com.salud360.core.model.auth.Rol
import com.salud360.core.model.auth.Usuario
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Cuándo se guardan y se borran el mail y la contraseña recordados ([RecordarIngreso]) con una credencial falsa en memoria y un
 * almacén de texto en un mapa. Mails y contraseñas inventados.
 */
class RecordarIngresoTest {
    private val almacen = object : AlmacenDeTexto {
        val valores = mutableMapOf<String, String>()
        override fun leer(clave: String): String? = valores[clave]
        override fun guardar(clave: String, valor: String) { valores[clave] = valor }
        override fun borrar(clave: String) { valores.remove(clave) }
    }
    private val credencial = CredencialFalsa()
    private val recordar = RecordarIngreso(almacen, credencial)

    private val sesion = Sesion(Usuario("u-1", EMAIL, "Prueba", "Medico", Rol.MEDICO), "tok-prueba")
    private val ambas = RecordarIngreso.Marcas(email = true, password = true)
    private val soloMail = RecordarIngreso.Marcas(email = true, password = false)

    private suspend fun despues(r: ResultadoLogin, marcas: RecordarIngreso.Marcas = ambas, password: String = "clave-de-prueba") =
        recordar.despuesDelIngreso(" Medico@Ejemplo.test ", password, marcas, r)

    @Test
    fun sin_nada_guardado_abre_vacio() = runBlocking {
        assertEquals(RecordarIngreso.Recordado("", "", RecordarIngreso.Marcas(email = false, password = false)), recordar.cargar())
    }

    @Test
    fun el_ingreso_online_que_sale_bien_guarda_mail_y_contrasena() = runBlocking {
        assertFalse(despues(ResultadoLogin.Ok(sesion)))
        assertEquals(Credenciales(EMAIL, "clave-de-prueba"), credencial.leer())
        assertEquals(RecordarIngreso.Recordado(EMAIL, "clave-de-prueba", ambas), recordar.cargar())
    }

    @Test
    fun sin_la_casilla_solo_se_guarda_el_mail() = runBlocking {
        despues(ResultadoLogin.Ok(sesion), soloMail)
        assertNull(credencial.leer())
        assertEquals(RecordarIngreso.Recordado(EMAIL, "", soloMail), recordar.cargar())
    }

    @Test
    fun no_se_guarda_si_el_ingreso_no_sale_bien() = runBlocking {
        despues(ResultadoLogin.Error("algo falló"))
        despues(ResultadoLogin.SinConexionYSinSesionPrevia)
        despues(ResultadoLogin.LicenciaVencida(sesion))
        despues(ResultadoLogin.CredencialesInvalidas("Mail o contraseña incorrectos", 401))
        assertNull(credencial.leer())
    }

    @Test
    fun el_ingreso_sin_senal_no_guarda_la_contrasena_que_nadie_valido() = runBlocking {
        despues(ResultadoLogin.Ok(sesion, offline = true), password = "otra-clave-de-prueba")
        assertNull(credencial.leer())
        // La que ya estaba guardada (validada antes por turnos) sigue.
        credencial.guardar(Credenciales(EMAIL, "clave-de-prueba"))
        despues(ResultadoLogin.Ok(sesion, offline = true), password = "otra-clave-de-prueba")
        assertEquals(Credenciales(EMAIL, "clave-de-prueba"), credencial.leer())
    }

    @Test
    fun destildar_la_contrasena_la_borra_enseguida() = runBlocking {
        despues(ResultadoLogin.Ok(sesion))
        assertEquals(soloMail, recordar.marcarPassword(false, ambas))
        assertNull(credencial.leer())
        // El mail sigue recordado.
        assertEquals(EMAIL, recordar.cargar().email)
    }

    @Test
    fun tildar_la_contrasena_tilda_el_mail_y_no_guarda_nada_todavia() = runBlocking {
        val marcas = recordar.marcarPassword(true, RecordarIngreso.Marcas(email = false, password = false))
        assertEquals(ambas, marcas)
        assertNull(credencial.leer())
        assertTrue(almacen.valores.isEmpty())
    }

    @Test
    fun destildar_el_mail_destilda_y_borra_la_contrasena() = runBlocking {
        despues(ResultadoLogin.Ok(sesion))
        assertEquals(RecordarIngreso.Marcas(email = false, password = false), recordar.marcarEmail(false, ambas))
        assertNull(credencial.leer())
        assertEquals(RecordarIngreso.Recordado("", "", RecordarIngreso.Marcas(email = false, password = false)), recordar.cargar())
    }

    @Test
    fun tildar_el_mail_no_tilda_la_contrasena() = runBlocking {
        assertEquals(soloMail, recordar.marcarEmail(true, RecordarIngreso.Marcas(email = false, password = false)))
    }

    @Test
    fun si_turnos_rechaza_la_contrasena_recordada_se_borra_y_se_vacia_el_campo() = runBlocking {
        despues(ResultadoLogin.Ok(sesion))
        val vaciar = despues(ResultadoLogin.CredencialesInvalidas("Mail o contraseña incorrectos", 401))
        assertTrue(vaciar)
        assertNull(credencial.leer())
        // El mail sigue recordado.
        assertEquals(EMAIL, recordar.cargar().email)
    }

    @Test
    fun si_turnos_rechaza_otra_contrasena_la_recordada_sigue() = runBlocking {
        despues(ResultadoLogin.Ok(sesion))
        val vaciar = despues(ResultadoLogin.CredencialesInvalidas("Mail o contraseña incorrectos", 401), password = "mal-escrita")
        assertFalse(vaciar)
        assertEquals(Credenciales(EMAIL, "clave-de-prueba"), credencial.leer())
    }

    private companion object {
        const val EMAIL = "medico@ejemplo.test"
    }
}
