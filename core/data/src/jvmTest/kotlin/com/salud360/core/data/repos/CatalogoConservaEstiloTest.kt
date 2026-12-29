package com.salud360.core.data.repos

import com.salud360.core.data.admin.AlmacenDeTexto
import com.salud360.core.data.admin.Vigencia
import com.salud360.core.data.admin.VigenciaDelCatalogo
import com.salud360.core.data.admin.VigenciaDelCatalogo.Catalogo
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.TurnosOnlineClient
import com.salud360.core.data.uno
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.database.createDatabase
import com.salud360.core.model.TobbIds
import com.salud360.core.model.tobb.TobbConsultorio
import com.salud360.core.model.tobb.TobbMedico
import com.salud360.core.model.tobb.TobbPerfil
import com.salud360.core.model.tobb.TobbUsuario
import com.salud360.core.model.turnos.Consultorio
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Spec 010 (T5, RF-32, RF-46, RF-50; plan §4.3): `upsertConsultorio` es posicional (`INSERT OR REPLACE`), así que cada camino
 * que arma un `Consultorio` desde turnos tiene que copiar del previo el estilo y el ícono guardados. Los cuatro caminos: el
 * catálogo del administrador (y el alta y el activar/desactivar, que pasan por el mismo lugar), el alta de desconocidos del
 * catálogo común, el inicio de sesión (`TurnosImportador`) y el de `:server` (`TurnosBridge`, que usa la misma
 * `conEstiloEIconoDe` y no tiene tests propios). Nada queda `dirty`.
 *
 * Turnos falso en `127.0.0.1` y base temporal. Datos inventados.
 */
class CatalogoConservaEstiloTest {
    private class Almacen : AlmacenDeTexto {
        val valores = mutableMapOf<String, String>()
        override fun leer(clave: String) = valores[clave]
        override fun guardar(clave: String, valor: String) { valores[clave] = valor }
        override fun borrar(clave: String) { valores.remove(clave) }
    }

    private suspend fun base(): Salud360Db {
        val archivo = File.createTempFile("salud360-010-catalogo", ".db").also { it.delete(); it.deleteOnExit() }
        return createDatabase(DriverFactory(archivo.absolutePath))
    }

    /** Un consultorio con estilo propio y un ícono guardado, como lo dejarían `EstiloDeConsultorios` (T7). */
    private fun conEstilo(n: Long, nombre: String = "Dique Inventado 433", activo: Boolean = true) = Consultorio(
        TobbIds.consultorio(n), nombre, "Bulevar Inventado 505", "0000001", foto = "viejo.png",
        colorPrimario = "#1a5276", colorSecundario = "#2e86c1", activo = activo,
        colorTerciario = "#85c1e9", colorTitulo = "#ffffff", colorSubtitulo = "#d4e6f1", tipoLetra = "Georgia, serif",
        estiloEstado = Consultorio.ESTILO_PROPIO, iconoVersion = "c$n" + "_1700000000_abc.png",
        iconoEstado = Consultorio.ICONO_GUARDADO, iconoRuta = "consultorios/c$n.png",
    )

    private suspend fun Salud360Db.consultorio(n: Long): Consultorio? = turnosQueries.consultorioPorId(TobbIds.consultorio(n)).uno { it.toModel() }

    private suspend fun Salud360Db.nadaDirty() = assertEquals(emptyList(), turnosQueries.consultoriosDirty().lista { it.id })

    /** Lo que guarda la spec 010 de un consultorio: tiene que quedar igual después de cualquier catálogo. */
    private fun Consultorio.estiloEIcono() = listOf(
        foto, colorPrimario, colorSecundario, colorTerciario, colorTitulo, colorSubtitulo, tipoLetra, estiloEstado,
        iconoVersion, iconoEstado, iconoRuta,
    )

    // ---------- La función que usan los cuatro caminos ----------

    @Test
    fun conEstiloEIconoDe_copia_todo_lo_del_estilo_y_del_icono_y_nada_mas() {
        val previo = conEstilo(3, nombre = "Nombre viejo", activo = false)
        val informado = Consultorio(TobbIds.consultorio(3), "Nombre nuevo", "Calle nueva", "999", activo = true)
        val r = informado.conEstiloEIconoDe(previo)
        assertEquals(previo.estiloEIcono(), r.estiloEIcono())
        assertEquals(listOf("Nombre nuevo", "Calle nueva", "999", true), listOf(r.nombre, r.direccion, r.telefono, r.activo))
        assertEquals(informado, informado.conEstiloEIconoDe(null), "sin previo queda como vino")
    }

    @Test
    fun un_consultorio_nuevo_arranca_sin_dato_de_estilo_ni_de_icono() {
        val c = Consultorio("c1", "Nuevo")
        assertEquals(Consultorio.ESTILO_SIN_DATO, c.estiloEstado)
        assertEquals(Consultorio.ICONO_DESCONOCIDO, c.iconoEstado)
        assertEquals(listOf(null, null, null, null, null, null), listOf(c.colorTerciario, c.colorTitulo, c.colorSubtitulo, c.tipoLetra, c.iconoVersion, c.iconoRuta))
    }

    // ---------- 1. Catálogo del administrador, alta y activar/desactivar (`guardarDeTurnos`) ----------

    private fun agenda(db: Salud360Db, turnos: TurnosFalsoDeAgenda, vigencia: VigenciaDelCatalogo = VigenciaDelCatalogo(Almacen())) =
        AgendaTurnosOnline(db, TurnosOnlineClient(turnos.url).apply { token = TOKEN }, vigencia, turnos.url)

    @Test
    fun el_catalogo_del_administrador_conserva_estilo_e_icono() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val db = base()
            db.turnosQueries.upsertConsultorio(conEstilo(3, nombre = "Viejo").toRow(1, dirty = false))
            turnos.responderA(
                "GET", "consultorios-admin", 200,
                """{"ok":true,"consultorios":[{"id":3,"nombre":"Dique Inventado 433","direccion":"Otra 1","telefono":"2","activo":0}]}""",
            )

            agenda(db, turnos).traerConsultoriosAdmin()

            val c = db.consultorio(3)!!
            assertEquals(conEstilo(3).estiloEIcono(), c.estiloEIcono())
            assertEquals(listOf("Dique Inventado 433", "Otra 1", "2", false), listOf(c.nombre, c.direccion, c.telefono, c.activo), "lo demás, de turnos")
            db.nadaDirty()
        }
    }

    @Test
    fun la_reactivacion_conserva_estilo_e_icono() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val db = base()
            db.turnosQueries.upsertConsultorio(conEstilo(4, activo = false).toRow(1, dirty = false))
            turnos.responderA(
                "POST", "consultorios", 200,
                """{"ok":true,"resultado":"reactivado","consultorio":{"id":4,"nombre":"Dique Inventado 433","direccion":"Bulevar Inventado 505","telefono":"0000001","activo":1}}""",
            )

            agenda(db, turnos).crearConsultorio("Dique Inventado 433", "Bulevar Inventado 505", "0000001")

            assertEquals(conEstilo(4).estiloEIcono(), db.consultorio(4)!!.estiloEIcono())
            assertEquals(true, db.consultorio(4)!!.activo)
            db.nadaDirty()
        }
    }

    @Test
    fun activar_o_desactivar_conserva_estilo_e_icono() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val db = base()
            db.turnosQueries.upsertConsultorio(conEstilo(3).toRow(1, dirty = false))
            turnos.responderA(
                "PUT", "consultorios/3/activo", 200,
                """{"ok":true,"consultorio":{"id":3,"nombre":"Dique Inventado 433","direccion":"Bulevar Inventado 505","telefono":"0000001","activo":0}}""",
            )

            agenda(db, turnos).cambiarActivoConsultorio(TobbIds.consultorio(3), activo = false)

            assertEquals(conEstilo(3).estiloEIcono(), db.consultorio(3)!!.estiloEIcono())
            assertEquals(false, db.consultorio(3)!!.activo)
            db.nadaDirty()
        }
    }

    // ---------- 2. Catálogo común (`sincronizarAdministracion`) ----------

    @Test
    fun el_catalogo_comun_no_toca_al_conocido_y_el_desconocido_entra_sin_dato() = runBlocking {
        TurnosFalsoDeAgenda().use { turnos ->
            val db = base()
            db.turnosQueries.upsertConsultorio(conEstilo(5, nombre = "Conocido").toRow(1, dirty = false))
            turnos.consultoriosDelCatalogo = """[{"id":5,"nombre":"Otro nombre"},{"id":6,"nombre":"Desconocido"}]"""

            agenda(db, turnos).sincronizarAdministracion()

            assertEquals(conEstilo(5, nombre = "Conocido"), db.consultorio(5), "el conocido queda entero")
            val nuevo = db.consultorio(6)!!
            assertEquals("Desconocido", nuevo.nombre)
            assertEquals(Consultorio.ESTILO_SIN_DATO, nuevo.estiloEstado)
            assertEquals(Consultorio.ICONO_DESCONOCIDO, nuevo.iconoEstado)
            db.nadaDirty()
        }
    }

    // ---------- 3. Inicio de sesión (`TurnosImportador`) ----------

    private val turnosActual = "http://127.0.0.1:1"

    private fun perfil() = TobbPerfil(
        TobbUsuario(12, "Medico", "medico@ejemplo.test", 2), "medico",
        medico = TobbMedico(
            id = 7, nombre = "Medico7", apellido = "Prueba", especialidadId = 3, especialidad = "Clínica", consultorioId = 5,
            consultorio = TobbConsultorio(5, "Nombre del perfil", "Otra 1", "999"),
        ),
    )

    @Test
    fun el_inicio_de_sesion_conserva_estilo_e_icono_vigente_o_no() = runBlocking {
        for (vigente in listOf(true, false)) {
            val db = base()
            db.turnosQueries.upsertConsultorio(conEstilo(5).toRow(1, dirty = false))
            val vigencia = VigenciaDelCatalogo(Almacen())
            if (vigente) vigencia.fijar(Catalogo.CONSULTORIOS, Vigencia(turnosActual, setOf(TobbIds.consultorio(5))))

            TurnosImportador(db, vigencia, turnosActual).importar(perfil())

            val c = db.consultorio(5)!!
            assertEquals(conEstilo(5).estiloEIcono(), c.estiloEIcono(), "vigente = $vigente")
            assertEquals(if (vigente) "Dique Inventado 433" else "Nombre del perfil", c.nombre)
            db.nadaDirty()
        }
    }

    @Test
    fun el_inicio_de_sesion_sin_vigencia_tambien_conserva() = runBlocking {
        val db = base()
        db.turnosQueries.upsertConsultorio(conEstilo(5).toRow(1, dirty = false))
        TurnosImportador(db).importar(perfil())
        assertEquals(conEstilo(5).estiloEIcono(), db.consultorio(5)!!.estiloEIcono())
    }

    private companion object {
        const val TOKEN = "tok-de-prueba"
    }
}
