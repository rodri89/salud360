package com.salud360.core.data.repos

import com.salud360.core.data.admin.AlmacenDeTexto
import com.salud360.core.data.consultorio.BLANCO
import com.salud360.core.data.consultorio.ColoresDelTema
import com.salud360.core.data.mappers.toRow
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.Salud360Db
import com.salud360.core.database.createDatabase
import com.salud360.core.model.TobbIds
import com.salud360.core.model.auth.PerfilMedico
import com.salud360.core.model.auth.PerfilSecretaria
import com.salud360.core.model.auth.Rol
import com.salud360.core.model.auth.Sesion
import com.salud360.core.model.auth.Usuario
import com.salud360.core.model.turnos.Consultorio
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Spec 010 (T8; RF-22 a RF-29, RF-33, RF-34): `TemaDelConsultorio` arma el tema de la sesión con la copia del consultorio del
 * tema y recuerda el último aplicado por usuario. Base temporal y almacén en memoria; datos inventados.
 */
class TemaDelConsultorioTest {
    private class Almacen : AlmacenDeTexto {
        val valores = mutableMapOf<String, String>()
        override fun leer(clave: String) = valores[clave]
        override fun guardar(clave: String, valor: String) { valores[clave] = valor }
        override fun borrar(clave: String) { valores.remove(clave) }
    }

    private suspend fun base(): Salud360Db {
        val archivo = File.createTempFile("salud360-010-tema", ".db").also { it.delete(); it.deleteOnExit() }
        return createDatabase(DriverFactory(archivo.absolutePath))
    }

    private suspend fun Salud360Db.sembrar(n: Long, activo: Boolean = true, primario: String = "#1a5276", icono: String? = null) =
        turnosQueries.upsertConsultorio(
            Consultorio(
                TobbIds.consultorio(n), "Consultorio Inventado $n", activo = activo, colorPrimario = primario,
                colorTitulo = "#ffffff", estiloEstado = Consultorio.ESTILO_PROPIO, iconoVersion = icono?.let { "v$n" },
                iconoEstado = if (icono != null) Consultorio.ICONO_GUARDADO else Consultorio.ICONO_SIN_ICONO, iconoRuta = icono,
            ).toRow(1, dirty = false),
        )

    private fun medico(principal: String?, usuario: Long = 12) = Sesion(
        Usuario(TobbIds.usuario(usuario), "medico@ejemplo.test", "Ana", "Inventada", Rol.MEDICO), "tok",
        medico = PerfilMedico(TobbIds.medico(7), emptyList(), tieneTurnos = true, consultorioId = principal),
    )

    private fun secretaria(vararg consultorios: Long, usuario: Long = 20) = Sesion(
        Usuario(TobbIds.usuario(usuario), "secretaria@ejemplo.test", "Luis", "Inventado", Rol.SECRETARIA), "tok",
        secretaria = PerfilSecretaria(TobbIds.secretaria(3), consultorios.map { TobbIds.consultorio(it) }, emptyList()),
    )

    private val admin = Sesion(Usuario(TobbIds.usuario(1), "admin@ejemplo.test", "Admin", "Inventado", Rol.ADMIN), "tok")

    @Test
    fun medico_con_su_principal_y_con_el_principal_inactivo_conserva() = runBlocking {
        val db = base()
        db.sembrar(5, icono = "/tmp/icono-5.png")
        val tema = TemaDelConsultorio(db, Almacen())

        val t = tema.temaDe(medico(TobbIds.consultorio(5))).first()!!
        assertEquals(ColoresDelTema(primario = "#1a5276", sobrePrimario = BLANCO), t.colores)
        assertEquals("Consultorio Inventado 5", t.cabecera.titulo)
        assertEquals("Ana Inventada · Médico", t.cabecera.subtitulo)
        assertEquals("#ffffff", t.cabecera.colorTitulo)
        assertEquals("/tmp/icono-5.png", t.cabecera.icono)

        db.sembrar(5, activo = false, icono = "/tmp/icono-5.png")
        assertEquals(t, tema.temaDe(medico(TobbIds.consultorio(5))).first(), "RF-33: el principal desactivado sigue con lo guardado")
    }

    @Test
    fun medico_sin_principal_y_administrador_sin_tema() = runBlocking {
        val db = base()
        db.sembrar(5)
        val tema = TemaDelConsultorio(db, Almacen())
        assertNull(tema.temaDe(medico(null)).first())
        assertNull(tema.temaDe(admin).first())
        assertNull(tema.temaDe(null).first())
    }

    @Test
    fun secretaria_con_uno_varios_o_ninguno() = runBlocking {
        val db = base()
        db.sembrar(4, primario = "#444444")
        db.sembrar(5)
        val almacen = Almacen()
        val tema = TemaDelConsultorio(db, almacen)

        assertEquals("Consultorio Inventado 4", tema.temaDe(secretaria(4)).first()?.cabecera?.titulo)
        assertEquals("Luis Inventado · Secretaria", tema.temaDe(secretaria(4)).first()?.cabecera?.subtitulo)
        assertEquals(
            "Consultorio Inventado 4", tema.temaDe(secretaria()).first()?.cabecera?.titulo,
            "RF-33: sin ninguno activo mantiene el último aplicado",
        )
        assertNull(tema.temaDe(secretaria(4, 5)).first(), "con varios, el estilo por defecto")
        assertNull(tema.temaDe(secretaria()).first(), "el último aplicado fue el estilo por defecto")
        assertEquals("Consultorio Inventado 5", tema.temaDe(secretaria(5)).first()?.cabecera?.titulo)
    }

    @Test
    fun otro_usuario_no_ve_el_tema_anterior() = runBlocking {
        val db = base()
        db.sembrar(4)
        val almacen = Almacen()
        val tema = TemaDelConsultorio(db, almacen)
        assertEquals("Consultorio Inventado 4", tema.temaDe(secretaria(4, usuario = 20)).first()?.cabecera?.titulo)

        assertNull(tema.temaDe(secretaria(usuario = 21)).first(), "RF-34: otra secretaria sin consultorios no hereda el tema")
        assertEquals(TobbIds.consultorio(4), tema.ultimoAplicado(TobbIds.usuario(20)))
        assertNull(tema.ultimoAplicado(TobbIds.usuario(21)))
    }

    @Test
    fun sin_la_fila_del_consultorio_va_la_cabecera_sin_nombre_y_los_colores_de_la_app() = runBlocking {
        val tema = TemaDelConsultorio(base(), Almacen())
        val t = tema.temaDe(medico(TobbIds.consultorio(9))).first()!!
        assertNull(t.cabecera.titulo, "RF-24: el título de la app")
        assertNull(t.cabecera.icono)
        assertEquals(ColoresDelTema.DE_LA_APP, t.colores)
    }

    @Test
    fun el_tema_sigue_a_la_sesion_y_a_la_copia() = runBlocking {
        val db = base()
        db.sembrar(5)
        val sesion = MutableStateFlow<Sesion?>(null)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val tema = TemaDelConsultorio(db, Almacen(), sesion, scope)
            assertNull(tema.tema.value)
            sesion.value = medico(TobbIds.consultorio(5))
            withTimeout(5_000) { tema.tema.filterNotNull().first() }
            assertEquals(TobbIds.consultorio(5), tema.consultorioDelTemaId.value)

            // Llega otro estilo (el refresco del tema): el tema cambia sin volver a iniciar sesión.
            db.turnosQueries.guardarEstiloConsultorio("#000000", null, null, null, null, null, Consultorio.ESTILO_PROPIO.toLong(), TobbIds.consultorio(5))
            withTimeout(5_000) { tema.tema.first { it?.colores?.primario == "#000000" } }

            sesion.value = null
            withTimeout(5_000) { tema.tema.first { it == null } }
            assertNull(tema.consultorioDelTemaId.value)
        } finally {
            scope.cancel()
        }
    }
}
