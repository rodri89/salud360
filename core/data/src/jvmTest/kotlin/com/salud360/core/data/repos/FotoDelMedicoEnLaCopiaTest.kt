package com.salud360.core.data.repos

import com.salud360.core.data.admin.AlmacenDeTexto
import com.salud360.core.data.admin.VigenciaDelCatalogo
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.medico.FOTO_POR_DEFECTO
import com.salud360.core.data.network.ApiClient
import com.salud360.core.data.network.TurnosOnlineClient
import com.salud360.core.data.uno
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.database.createDatabase
import com.salud360.core.model.TobbIds
import com.salud360.core.model.auth.Medico
import com.salud360.core.model.tobb.TobbMedico
import com.salud360.core.model.tobb.TobbPerfil
import com.salud360.core.model.tobb.TobbUsuario
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Spec 013 (T5; RF-16, RF-17, RF-17b, RF-18, RF-20, RF-20b): la versión de la foto en la copia del dispositivo. La guarda
 * turnos (dueño): nada queda `dirty`, editar la tarjeta del médico no la pisa, y la imagen por defecto o el vacío son la
 * versión «sin foto» (antes se descartaban y quedaba la vieja). Turnos falso en `127.0.0.1`, base temporal, datos inventados.
 */
class FotoDelMedicoEnLaCopiaTest {
    private class Almacen : AlmacenDeTexto {
        val valores = mutableMapOf<String, String>()
        override fun leer(clave: String) = valores[clave]
        override fun guardar(clave: String, valor: String) { valores[clave] = valor }
        override fun borrar(clave: String) { valores.remove(clave) }
    }

    private val id7 = TobbIds.medico(7)

    private suspend fun base(): Salud360Db {
        val archivo = File.createTempFile("salud360-013-foto", ".db").also { it.delete(); it.deleteOnExit() }
        return createDatabase(DriverFactory(archivo.absolutePath))
    }

    private suspend fun Salud360Db.medico(): Medico? = authQueries.medicoPorId(id7).uno { it.toModel() }

    private suspend fun Salud360Db.nadaDirty() = assertEquals(emptyList(), authQueries.medicosDirty().lista { it.id })

    private suspend fun Salud360Db.sembrar(foto: String?) =
        authQueries.upsertMedico(Medico(id7, "tobb-u1007", "Medico7", "Prueba", foto = foto, telefono = "111").toRow(5, dirty = false))

    // ---------- La tarjeta del médico (RF-20b) y la consulta propia (RF-20) ----------

    @Test
    fun guardar_la_tarjeta_con_una_version_vieja_deja_la_de_la_base() = runBlocking {
        val db = base()
        db.sembrar("m7_2_nueva.png")
        val admin = AdminRepository(db, ApiClient("http://127.0.0.1:1"))
        // La tarjeta se abrió antes del cambio de foto: trae la versión vieja.
        admin.guardarMedico(Medico(id7, "tobb-u1007", "Medico7", "Prueba", foto = "m7_1_vieja.png", telefono = "222"))
        val m = db.medico()!!
        assertEquals("m7_2_nueva.png", m.foto, "no vuelve a la versión anterior")
        assertEquals("222", m.telefono, "lo local de la tarjeta sí se guarda")

        // Un médico que el dispositivo no tenía entra con la que trae.
        admin.guardarMedico(Medico(TobbIds.medico(8), "tobb-u1008", "Medico8", "Prueba", foto = "m8_1.png"))
        assertEquals("m8_1.png", db.authQueries.medicoPorId(TobbIds.medico(8)).uno { it.toModel() }!!.foto)
    }

    @Test
    fun guardar_la_foto_no_cambia_dirty_ni_updated_at_ni_nada_mas() = runBlocking {
        val db = base()
        db.sembrar("m7_1_vieja.png")
        val antes = db.authQueries.medicoPorId(id7).uno { it }!!
        db.authQueries.guardarFotoMedico("m7_2_nueva.png", id7)
        val despues = db.authQueries.medicoPorId(id7).uno { it }!!
        assertEquals(antes.copy(foto = "m7_2_nueva.png"), despues)
        assertEquals(listOf(5L, 0L), listOf(despues.updated_at, despues.dirty))
    }

    // ---------- El catálogo común (`sincronizarAdministracion`) ----------

    private suspend fun catalogo(db: Salud360Db, turnos: TurnosFalsoDeAgenda) =
        AgendaTurnosOnline(db, TurnosOnlineClient(turnos.url).apply { token = "tok-de-prueba" }, VigenciaDelCatalogo(Almacen()), turnos.url)
            .sincronizarAdministracion()

    @Test
    fun el_catalogo_con_la_imagen_por_defecto_o_vacia_pasa_a_sin_foto() = runBlocking {
        for (informada in listOf("medico_sin_foto.png", "", null)) {
            TurnosFalsoDeAgenda().use { turnos ->
                val db = base()
                db.sembrar("m7_1_vieja.png")
                turnos.medicos = listOf(TurnosFalsoDeAgenda.MedicoFalso(7, foto = informada, fotoPresente = true))
                catalogo(db, turnos)
                assertEquals(FOTO_POR_DEFECTO, db.medico()!!.foto, "informada: $informada")
                db.nadaDirty()
            }
        }
    }

    @Test
    fun el_catalogo_con_un_nombre_lo_guarda_y_sin_el_campo_conserva() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val db = base()
            db.sembrar("m7_1_vieja.png")
            turnos.medicos = listOf(TurnosFalsoDeAgenda.MedicoFalso(7, foto = "m7_2_nueva.png", fotoPresente = true))
            catalogo(db, turnos)
            assertEquals("m7_2_nueva.png", db.medico()!!.foto)

            turnos.medicos = listOf(TurnosFalsoDeAgenda.MedicoFalso(7))
            catalogo(db, turnos)
            assertEquals("m7_2_nueva.png", db.medico()!!.foto, "un turnos viejo sin el campo no la borra")
            db.nadaDirty()
        }
    }

    // ---------- El inicio de sesión (`TurnosImportador`) ----------

    private fun perfil(foto: String?) = TobbPerfil(
        TobbUsuario(1007, "Medico7 Prueba", "medico7@ejemplo.test", 2), "medico",
        medico = TobbMedico(id = 7, nombre = "Medico7", apellido = "Prueba", foto = foto),
    )

    @Test
    fun el_inicio_de_sesion_con_la_imagen_por_defecto_o_vacia_pasa_a_sin_foto() = runBlocking {
        for (informada in listOf("medico_sin_foto.png", "")) {
            val db = base()
            db.sembrar("m7_1_vieja.png")
            TurnosImportador(db).importar(perfil(informada))
            assertEquals(FOTO_POR_DEFECTO, db.medico()!!.foto, "informada: «$informada» (antes se conservaba la vieja)")
            db.nadaDirty()
        }
    }

    @Test
    fun el_inicio_de_sesion_con_un_nombre_lo_guarda_y_sin_dato_conserva() = runBlocking {
        val db = base()
        db.sembrar("m7_1_vieja.png")
        TurnosImportador(db).importar(perfil("m7_2_nueva.png"))
        assertEquals("m7_2_nueva.png", db.medico()!!.foto)
        // El perfil no distingue «no vino» de `null`: se toma como ausente y se conserva.
        TurnosImportador(db).importar(perfil(null))
        assertEquals("m7_2_nueva.png", db.medico()!!.foto)
        db.nadaDirty()
    }

    // ---------- Corrección vuelta 1 (RF-13b, tercer caso): las lecturas avisan la versión que informó turnos ----------

    @Test
    fun el_catalogo_avisa_la_version_informada_para_reintentar_si_habia_fallado() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val db = base()
            db.sembrar("m7_1_vieja.png")
            val informadas = mutableListOf<String>()
            turnos.medicos = listOf(
                TurnosFalsoDeAgenda.MedicoFalso(7, foto = "m7_2_nueva.png", fotoPresente = true),
                TurnosFalsoDeAgenda.MedicoFalso(8, foto = "medico_sin_foto.png", fotoPresente = true),
                TurnosFalsoDeAgenda.MedicoFalso(9),
            )
            AgendaTurnosOnline(
                db, TurnosOnlineClient(turnos.url).apply { token = "tok-de-prueba" }, VigenciaDelCatalogo(Almacen()), turnos.url,
                alLeerFotoDeMedico = { informadas += it },
            ).sincronizarAdministracion()
            assertEquals(listOf("m7_2_nueva.png"), informadas, "solo las fotos propias que vinieron: ni «sin foto» ni el campo ausente")
        }
    }

    @Test
    fun el_catalogo_con_fotos_de_medicos_reintenta_la_que_habia_fallado() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val db = base()
            db.sembrar("m7_1_vieja.png")
            val cliente = TurnosOnlineClient(turnos.url).apply { token = "tok-de-prueba" }
            val fotos = FotosDeMedicos(db, cliente, ahora = { 1_000_000L })
            // El turnos falso no tiene la foto: la descarga falla y queda recordada.
            assertEquals(com.salud360.core.data.medico.EstadoDeFoto.NoSeCargo, kotlinx.coroutines.withTimeout(5_000) {
                fotos.observar(id7).first { it != com.salud360.core.data.medico.EstadoDeFoto.Cargando }
            })
            val pedidosDeFoto = { turnos.pedidosA("/api/salud360/medicos/7/foto").size }
            assertEquals(1, pedidosDeFoto())
            turnos.medicos = listOf(TurnosFalsoDeAgenda.MedicoFalso(7, foto = "m7_1_vieja.png", fotoPresente = true))
            AgendaTurnosOnline(db, cliente, VigenciaDelCatalogo(Almacen()), turnos.url, alLeerFotoDeMedico = fotos::invalidarSiFallo)
                .sincronizarAdministracion()
            kotlinx.coroutines.withTimeout(5_000) { fotos.observar(id7).first { it != com.salud360.core.data.medico.EstadoDeFoto.Cargando } }
            assertEquals(2, pedidosDeFoto(), "la lectura volvió a informar la versión: se reintentó")
        }
    }

    @Test
    fun el_inicio_de_sesion_avisa_la_version_informada() = runBlocking {
        val db = base()
        db.sembrar("m7_1_vieja.png")
        val informadas = mutableListOf<String>()
        TurnosImportador(db, alLeerFotoDeMedico = { informadas += it }).importar(perfil("m7_2_nueva.png"))
        TurnosImportador(db, alLeerFotoDeMedico = { informadas += it }).importar(perfil("medico_sin_foto.png"))
        TurnosImportador(db, alLeerFotoDeMedico = { informadas += it }).importar(perfil(null))
        assertEquals(listOf("m7_2_nueva.png"), informadas)
    }
}
