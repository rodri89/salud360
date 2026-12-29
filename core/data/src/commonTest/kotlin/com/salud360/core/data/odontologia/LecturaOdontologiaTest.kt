package com.salud360.core.data.odontologia

import com.salud360.core.data.hcgeneral.esIdDeLaWeb
import com.salud360.core.data.repos.PacientesHcRepository
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.EstadoConsulta
import com.salud360.core.model.pacientes.PacienteExtra
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Ids, estados, fechas y visibilidad de lo que se lee de la web de odontología (spec 102, T9). */
class LecturaOdontologiaTest {

    // ---------- Ids (RF-55) ----------

    @Test
    fun cada_dato_de_la_web_tiene_su_id_odw() {
        assertEquals("odw-c42", IdsOdontologiaWeb.consulta(42))
        assertEquals("odw-p5", IdsOdontologiaWeb.plan(5))
        assertEquals("odw-t26", IdsOdontologiaWeb.trabajo(26))
        assertEquals("odw-r9001", IdsOdontologiaWeb.radiografia(9001))
        assertEquals("odw-f9001", IdsOdontologiaWeb.archivoRadiografia(9001))
        assertEquals("odw-alerta-1", IdsOdontologiaWeb.alerta(1))
        assertEquals("odw-odontograma-1", IdsOdontologiaWeb.odontograma(1))
    }

    @Test
    fun traer_lo_mismo_dos_veces_da_el_mismo_id() {
        assertEquals(IdsOdontologiaWeb.trabajo(26), IdsOdontologiaWeb.trabajo(26))
        assertEquals(IdsOdontologiaWeb.alerta(3), IdsOdontologiaWeb.alerta(3))
    }

    @Test
    fun los_ids_no_se_pisan_entre_tipos() {
        val ids = listOf(
            IdsOdontologiaWeb.consulta(1), IdsOdontologiaWeb.plan(1), IdsOdontologiaWeb.trabajo(1),
            IdsOdontologiaWeb.radiografia(1), IdsOdontologiaWeb.archivoRadiografia(1), IdsOdontologiaWeb.alerta(1),
            IdsOdontologiaWeb.odontograma(1),
        )
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun los_ids_de_la_web_no_coinciden_con_los_del_dispositivo_ni_con_los_de_la_hc_general() {
        for (id in listOf(IdsOdontologiaWeb.consulta(1), IdsOdontologiaWeb.alerta(1), IdsOdontologiaWeb.trabajo(1))) {
            assertTrue(esDeLaWebOdontologia(id))
            assertFalse(esIdDeLaWeb(id), "$id parece de la HC general")
        }
        // Los de la 101 en el dispositivo.
        for (id in listOf("odo_alerta:p1", "odo_odontograma:p1", "c0ffee-1234", "hcc-c5")) {
            assertFalse(esDeLaWebOdontologia(id), id)
        }
    }

    @Test
    fun el_id_de_la_web_se_recupera_del_id_propio() {
        assertEquals(42L, remotoIdDeLaWeb(IdsOdontologiaWeb.consulta(42)))
        assertEquals(5L, remotoIdDeLaWeb(IdsOdontologiaWeb.plan(5)))
        assertEquals(26L, remotoIdDeLaWeb(IdsOdontologiaWeb.trabajo(26)))
        assertEquals(9001L, remotoIdDeLaWeb(IdsOdontologiaWeb.radiografia(9001)))
        assertEquals(9001L, remotoIdDeLaWeb(IdsOdontologiaWeb.archivoRadiografia(9001)))
    }

    @Test
    fun ids_que_no_son_de_una_fila_de_la_web_no_tienen_id_de_la_web() {
        for (id in listOf("odw-alerta-1", "odw-odontograma-1", "odw-c", "odw-cx", "odw-x5", "odo_plan:1", "hcc-c5", "")) {
            assertNull(remotoIdDeLaWeb(id), id)
        }
    }

    // ---------- Visibilidad (RF-50, RF-52, RF-53) ----------

    @Test
    fun mientras_rija_la_lectura_solo_se_ve_lo_de_la_web() {
        assertTrue(LECTURA_ACTIVA)
        assertTrue(visibleEnLectura(IdsOdontologiaWeb.trabajo(26)))
        assertTrue(visibleEnLectura(IdsOdontologiaWeb.consulta(42)))
        assertFalse(visibleEnLectura("odo_alerta:p1"))
        assertFalse(visibleEnLectura("c0ffee-1234"))
    }

    @Test
    fun sin_la_lectura_activa_se_ve_todo() {
        assertTrue(visibleEnLectura("odo_alerta:p1", lecturaActiva = false))
        assertTrue(visibleEnLectura(IdsOdontologiaWeb.trabajo(26), lecturaActiva = false))
    }

    // ---------- Estado de las consultas (RF-41) ----------

    @Test
    fun en_curso_es_abierta_y_cerrada_es_cerrada() {
        assertEquals(EstadoConsulta.ABIERTA, estadoDeConsultaWeb("en_curso", 2))
        assertEquals(EstadoConsulta.CERRADA, estadoDeConsultaWeb("cerrada", 1))
    }

    @Test
    fun manda_activo_y_si_no_coincide_el_estado_en_texto() {
        assertEquals(EstadoConsulta.ABIERTA, estadoDeConsultaWeb("cerrada", 2))
        assertEquals(EstadoConsulta.ABIERTA, estadoDeConsultaWeb("en_curso", 0))
        assertEquals(EstadoConsulta.CERRADA, estadoDeConsultaWeb("", 1))
        assertEquals(EstadoConsulta.CERRADA, estadoDeConsultaWeb("otra", 9))
    }

    // ---------- Fechas (RF-41, RF-45) ----------

    @Test
    fun la_fecha_de_la_consulta_es_la_que_manda_la_web_en_hora_de_argentina() {
        assertEquals(LocalDate(2026, 11, 20), fechaDeConsultaWeb("2026-11-20", "2026-11-20 23:30:00"))
    }

    @Test
    fun sin_fecha_se_usa_el_dia_de_creada_y_sin_las_dos_es_null() {
        assertEquals(LocalDate(2026, 11, 20), fechaDeConsultaWeb(null, "2026-11-20 23:30:00"))
        assertEquals(LocalDate(2026, 11, 20), fechaDeConsultaWeb("rota", "2026-11-20 23:30:00"))
        assertNull(fechaDeConsultaWeb(null, null))
        assertNull(fechaDeConsultaWeb("", "x"))
    }

    @Test
    fun creada_se_lee_tal_cual_porque_ya_viene_en_hora_de_argentina() {
        assertEquals(LocalDateTime(2026, 11, 20, 23, 30, 0), creadaDeConsultaWeb("2026-11-20 23:30:00"))
        assertNull(creadaDeConsultaWeb(null))
        assertNull(creadaDeConsultaWeb("2026-11-20"))
        assertNull(creadaDeConsultaWeb("0000-00-00 00:00:00"))
    }

    @Test
    fun una_marca_de_la_web_en_utc_se_pasa_a_hora_de_argentina() {
        assertEquals(LocalDateTime(2026, 11, 20, 7, 0, 0), utcAArgentina("2026-11-20 10:00:00"))
        // Cerca de la medianoche cambia el día.
        assertEquals(LocalDateTime(2026, 11, 20, 23, 30, 0), utcAArgentina("2026-11-21 02:30:00"))
        assertEquals(LocalDateTime(2026, 12, 31, 21, 15, 0), utcAArgentina("2027-01-01 00:15:00"))
        // Argentina no tiene horario de verano: en julio es igual.
        assertEquals(LocalDateTime(2026, 6, 30, 21, 15, 0), utcAArgentina("2026-07-01 00:15:00"))
    }

    @Test
    fun una_marca_que_no_se_entiende_es_null() {
        for (marca in listOf(null, "", "2026-11-20", "0000-00-00 00:00:00", "2026-02-30 10:00:00", "ayer", "2026-11-20T10:00:00Z")) {
            assertNull(utcAArgentina(marca), marca.toString())
        }
    }

    @Test
    fun las_consultas_van_de_la_mas_nueva_a_la_mas_vieja_y_a_igual_fecha_por_id_descendente() {
        val c = listOf(
            consultaWebLeida(1, "cerrada", 1, "2026-01-01", "2026-01-01 10:00:00"),
            consultaWebLeida(2, "cerrada", 1, "2026-03-01", "2026-03-01 10:00:00"),
            consultaWebLeida(3, "en_curso", 2, "2026-03-01", "2026-03-01 10:00:00"),
            consultaWebLeida(5, "cerrada", 1, null, null),
            consultaWebLeida(4, "cerrada", 1, "2026-02-01", "2026-02-01 09:00:00"),
        )
        assertEquals(listOf(3L, 2L, 4L, 1L, 5L), ordenarConsultasWeb(c).map { it.remotoId })
    }

    @Test
    fun la_consulta_leida_trae_su_id_propio_estado_y_fechas() {
        val c = consultaWebLeida(42, "en_curso", 2, "2026-11-20", "2026-11-20 23:30:00")
        assertEquals("odw-c42", c.id)
        assertEquals(42L, c.remotoId)
        assertEquals(EstadoConsulta.ABIERTA, c.estado)
        assertTrue(c.enCurso)
        assertEquals(LocalDate(2026, 11, 20), c.fecha)
        assertEquals(LocalDateTime(2026, 11, 20, 23, 30, 0), c.creada)
        assertFalse(consultaWebLeida(36, "cerrada", 1, "2025-10-14", null).enCurso)
    }

    // ---------- Spec 105 (RF-20): la lista con los dos tipos y la marca «Ortodoncia» ----------

    private fun consulta(id: String, fecha: LocalDate, estado: EstadoConsulta = EstadoConsulta.CERRADA, medicoId: String = "m1") =
        Consulta(id, "p1", medicoId, "odontologia", "consulta", fecha, estado, remotoId = if (id.startsWith("odw-c")) id.removePrefix("odw-c") else "")

    private fun extra(clave: String, valor: String = "1") = PacienteExtra("p1", "odontologia", clave, valor)

    private val vinculado = listOf(extra(PacientesHcRepository.EXTRA_HC_PACIENTE_ID, "7"))

    @Test
    fun las_de_ortodoncia_se_listan_junto_con_las_generales_por_fecha_con_su_marca() {
        val consultas = listOf(
            consulta("odw-c36", LocalDate(2025, 10, 14)),
            consulta("odw-c90", LocalDate(2026, 11, 20), EstadoConsulta.ABIERTA),
            consulta("odw-c43", LocalDate(2026, 11, 20)),
            consulta("odw-c91", LocalDate(2026, 1, 5)),
        )
        val extras = vinculado + extra(claveDeConsultaDeOrtodoncia("odw-c90")) + extra(claveDeConsultaDeOrtodoncia("odw-c91"))
        val filas = listaDeConsultasDeOdontologia(consultas, "m1", extras)
        assertEquals(listOf("odw-c90", "odw-c43", "odw-c91", "odw-c36"), filas.map { it.consulta.id }, "a igual fecha, la creada después")
        assertEquals(
            listOf(listOf(ETIQUETA_ORTODONCIA, ETIQUETA_EN_CURSO), emptyList(), listOf(ETIQUETA_ORTODONCIA), emptyList()),
            filas.map { it.etiquetas },
        )
        assertEquals("Ortodoncia", ETIQUETA_ORTODONCIA)
    }

    @Test
    fun la_de_ortodoncia_de_otro_medico_o_anulada_no_se_lista() {
        val consultas = listOf(
            consulta("odw-c90", LocalDate(2026, 11, 20), medicoId = "otro"),
            consulta("odw-c91", LocalDate(2026, 11, 21), EstadoConsulta.ANULADA),
            consulta("odw-c92", LocalDate(2026, 11, 19)),
        )
        val extras = vinculado + listOf("odw-c90", "odw-c91", "odw-c92").map { extra(claveDeConsultaDeOrtodoncia(it)) }
        assertEquals(listOf("odw-c92"), listaDeConsultasDeOdontologia(consultas, "m1", extras).map { it.consulta.id })
    }

    @Test
    fun la_de_ortodoncia_que_ya_no_figura_lleva_las_dos_marcas_y_sin_marca_es_general() {
        val consultas = listOf(consulta("odw-c90", LocalDate(2026, 11, 20)), consulta("odw-c43", LocalDate(2026, 11, 19)))
        val extras = vinculado + extra(claveDeConsultaDeOrtodoncia("odw-c90")) + extra("odo_ausente_odw-c90", "2026-11-21") +
            extra(claveDeConsultaDeOrtodoncia("odw-c43")).copy(especialidad = "clinica")
        assertEquals(
            listOf(listOf(ETIQUETA_ORTODONCIA, "Ya no figura en la web"), emptyList()),
            listaDeConsultasDeOdontologia(consultas, "m1", extras).map { it.etiquetas },
            "la marca de otra HC no cuenta",
        )
    }

    @Test
    fun la_creada_desde_la_app_va_primero_y_nunca_es_de_ortodoncia() {
        val consultas = listOf(consulta("odw-c90", LocalDate(2026, 11, 20)), consulta("odp-cabc", LocalDate(2026, 11, 20)))
        val filas = listaDeConsultasDeOdontologia(consultas, "m1", vinculado + extra(claveDeConsultaDeOrtodoncia("odw-c90")))
        assertEquals(listOf("odp-cabc", "odw-c90"), filas.map { it.consulta.id })
        assertEquals(listOf(listOf(TEXTO_FALTA_ENVIAR_CONSULTA), listOf(ETIQUETA_ORTODONCIA)), filas.map { it.etiquetas })
    }
}
