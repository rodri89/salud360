package com.salud360.core.data.odontologia

import com.salud360.core.data.hcgeneral.MotivoHc
import com.salud360.core.data.hcgeneral.motivoHc
import com.salud360.core.data.network.TobbException
import com.salud360.core.data.repos.PacientesHcRepository
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.EstadoConsulta
import com.salud360.core.model.pacientes.PacienteExtra
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Spec 102 (T18): los motivos de RF-60 con sus textos, la lista de consultas de la web (RF-41) y sus marcas (RF-41b). Puro. */
class MotivosOdontologiaTest {
    private val hc = "Odontología"
    private fun m(status: Int, codigo: String?, mensaje: String = "mensaje de la web") = motivoDeOdontologia(hc, TobbException(status, codigo, mensaje))

    // ---------- RF-60: cada motivo con su texto, nombrando la HC ----------

    @Test
    fun cada_motivo_sale_con_su_texto_y_nombra_la_hc() {
        assertEquals("Historia clínica de Odontología: sin conexión. Intentá de nuevo en un momento.", m(0, "red").texto)
        assertEquals("Historia clínica de Odontología: sesión vencida. Volvé a iniciar sesión.", m(401, "token").texto)
        assertEquals("Historia clínica de Odontología: no habilitada. Avisale al administrador.", m(403, "hc_no_habilitada").texto)
        assertEquals(
            "Historia clínica de Odontología: tu usuario no está vinculado en la web de odontología. Avisale al administrador de la web.",
            m(403, "medico_no_vinculado").texto,
        )
        assertEquals(
            "Historia clínica de Odontología: tu usuario está vinculado más de una vez en la web de odontología. Avisale al administrador de la web.",
            m(409, "medico_duplicado").texto,
        )
        assertEquals("Historia clínica de Odontología: licencia vencida. Comunicate con el administrador para renovarla.", m(403, "licencia_vencida").texto)
        assertEquals("Historia clínica de Odontología: demasiados pedidos seguidos. Intentá de nuevo en un momento.", m(429, "demasiados_pedidos").texto)
        assertEquals("Historia clínica de Odontología: demasiados pedidos seguidos. Intentá de nuevo en un momento.", m(429, null).texto)
        assertEquals(
            "Historia clínica de Odontología: turnosonlinebb no está disponible. Intentá de nuevo en un momento.",
            m(503, "tobb_caido").texto,
        )
        assertEquals("Historia clínica de Odontología: mensaje de la web", m(500, "otro").texto)
        assertEquals("Historia clínica de Odontología: algo raro", motivoDeOdontologia(hc, IllegalStateException("algo raro")).texto)
    }

    @Test
    fun turnos_no_disponible_no_es_sin_conexion_y_los_tipos_siguen_los_de_siempre() {
        assertEquals(MotivoHc.Tipo.OTRO, m(503, "tobb_caido").tipo)
        assertEquals(MotivoHc.Tipo.SIN_CONEXION, m(0, "red").tipo)
        assertEquals(MotivoHc.Tipo.MEDICO_NO_VINCULADO, m(409, "medico_duplicado").tipo)
        assertEquals(MotivoHc.Tipo.LICENCIA_VENCIDA, m(403, "licencia_vencida").tipo)
    }

    @Test
    fun los_del_paciente_salen_con_el_texto_de_rf23_a_rf25_y_rf29c() {
        val textos = listOf(
            TobbException(0, "documento_invalido", TextosVinculoOdontologia.documentoInvalido("12a")),
            TobbException(0, "sin_ficha", TextosVinculoOdontologia.sinFicha("30111222")),
            TobbException(0, "varias_fichas", TextosVinculoOdontologia.variasFichas("30111222")),
            TobbException(0, "ya_no_vinculado", TextosVinculoOdontologia.YA_NO_VINCULADO),
            TobbException(403, "no_corresponde", TextosVinculoOdontologia.YA_NO_VINCULADO),
        )
        for (e in textos) assertEquals(e.message, motivoDeOdontologia(hc, e).texto, e.codigo)
        assertEquals(
            "No hay una ficha de odontología con el DNI 30111222 en tu cartera de la web",
            motivoDeOdontologia(hc, textos[1]).texto,
        )
    }

    @Test
    fun la_cartera_de_odontologia_usa_sus_motivos_y_las_demas_los_de_siempre() {
        val dup = TobbException(409, "medico_duplicado", "x")
        assertEquals(motivoDeOdontologia(hc, dup), motivoDeLaCartera("odontologia", hc, dup))
        val caido = TobbException(503, "tobb_caido", "x")
        assertEquals(motivoHc("Pediatría", caido), motivoDeLaCartera("pediatria", "Pediatría", caido))
        assertEquals(motivoHc("Clínica", dup), motivoDeLaCartera("clinica", "Clínica", dup))
    }

    // ---------- RF-41: la lista de consultas de la web ----------

    private val medico = "m1"
    private fun c(id: String, fecha: LocalDate, estado: EstadoConsulta = EstadoConsulta.CERRADA, medicoId: String = medico, remoto: String = id.removePrefix("odw-c")) =
        Consulta(id, "p1", medicoId, "odontologia", "consulta", fecha, estado, remotoId = remoto)
    private val vinculado = listOf(PacienteExtra("p1", "odontologia", PacientesHcRepository.EXTRA_HC_PACIENTE_ID, "7"))

    @Test
    fun solo_las_de_la_web_del_medico_de_la_mas_nueva_a_la_mas_vieja_con_en_curso_y_fecha() {
        val consultas = listOf(
            c("odw-c36", LocalDate(2025, 10, 14)),
            c("odw-c42", LocalDate(2026, 11, 20), EstadoConsulta.ABIERTA),
            c("odw-c43", LocalDate(2026, 11, 20)),
            c("c-local", LocalDate(2026, 11, 21), EstadoConsulta.ABIERTA, remoto = ""),
            c("odw-c50", LocalDate(2026, 11, 21), medicoId = "otro"),
            c("odw-c51", LocalDate(2026, 11, 21), EstadoConsulta.ANULADA),
        )
        val filas = listaDeConsultasDeOdontologia(consultas, medico, vinculado)
        assertEquals(listOf("odw-c43", "odw-c42", "odw-c36"), filas.map { it.consulta.id }, "a igual fecha, la creada después")
        assertEquals(listOf("20/11/2026", "20/11/2026", "14/10/2025"), filas.map { it.fecha })
        assertEquals(listOf(emptyList(), listOf("En curso"), emptyList()), filas.map { it.etiquetas })
    }

    @Test
    fun la_creada_desde_la_app_se_lista_primero_con_falta_enviar_hasta_que_la_web_la_confirme() {
        // Spec 104 (RF-14): la `odp-c…` del dispositivo, junto con las de la web; la de otro médico no.
        val consultas = listOf(
            c("odw-c43", LocalDate(2026, 11, 22)),
            c("odp-cabc", LocalDate(2026, 11, 22), remoto = ""),
            c("odp-cotro", LocalDate(2026, 11, 22), medicoId = "otro", remoto = ""),
        )
        val filas = listaDeConsultasDeOdontologia(consultas, medico, vinculado)
        assertEquals(listOf("odp-cabc", "odw-c43"), filas.map { it.consulta.id })
        assertEquals(listOf(listOf("Falta enviar"), emptyList()), filas.map { it.etiquetas })
    }

    @Test
    fun la_que_ya_no_figura_lleva_su_marca_y_sigue_en_la_lista() {
        val extras = vinculado + PacienteExtra("p1", "odontologia", "odo_ausente_odw-c36", "2026-11-20")
        val filas = listaDeConsultasDeOdontologia(listOf(c("odw-c36", LocalDate(2025, 10, 14))), medico, extras)
        assertEquals(listOf("Ya no figura en la web"), filas.single().etiquetas)
    }

    @Test
    fun sin_vinculo_no_se_lista_nada_de_odontologia() {
        assertTrue(listaDeConsultasDeOdontologia(listOf(c("odw-c36", LocalDate(2025, 10, 14))), medico, emptyList()).isEmpty())
    }

    @Test
    fun un_error_no_se_ve_como_sin_datos() {
        assertEquals("Todavía no hay consultas de odontología en la web", textoSinConsultas(leyendo = false, conMotivo = false))
        assertEquals("Trayendo las consultas de la web…", textoSinConsultas(leyendo = true, conMotivo = false))
        assertNull(textoSinConsultas(leyendo = false, conMotivo = true), "el motivo de arriba dice por qué está vacía")
        assertNull(textoSinConsultas(leyendo = true, conMotivo = true))
        assertEquals("Lo ya traído de la web se sigue viendo.", TEXTO_BAJO_EL_MOTIVO)
    }

    // ---------- RF-41b: la consulta abierta ----------

    @Test
    fun la_consulta_de_la_web_abierta_dice_de_la_web_y_en_curso() {
        assertEquals(listOf("De la web", "En curso"), marcasDeConsultaDeOdontologia(c("odw-c42", LocalDate(2026, 11, 20), EstadoConsulta.ABIERTA)))
        assertEquals(listOf("De la web"), marcasDeConsultaDeOdontologia(c("odw-c36", LocalDate(2025, 10, 14))))
    }

    @Test
    fun la_consulta_de_ortodoncia_abierta_dice_tambien_ortodoncia() {
        // Spec 105 (RF-21): «De la web», «Ortodoncia» y «En curso», en ese orden.
        assertEquals(
            listOf("De la web", "Ortodoncia", "En curso"),
            marcasDeConsultaDeOdontologia(c("odw-c40", LocalDate(2026, 11, 20), EstadoConsulta.ABIERTA), deOrtodoncia = true),
        )
        assertEquals(listOf("De la web", "Ortodoncia"), marcasDeConsultaDeOdontologia(c("odw-c40", LocalDate(2026, 11, 20)), deOrtodoncia = true))
        assertEquals(listOf("De la web"), marcasDeConsultaDeOdontologia(c("odw-c36", LocalDate(2025, 10, 14)), deOrtodoncia = false))
    }

    @Test
    fun la_consulta_abierta_es_de_ortodoncia_solo_con_su_marca_de_odontologia() {
        val marca = PacienteExtra("p1", "odontologia", claveDeConsultaDeOrtodoncia("odw-c40"), "1")
        assertTrue(esConsultaAbiertaDeOrtodoncia("odw-c40", listOf(marca)))
        assertFalse(esConsultaAbiertaDeOrtodoncia("odw-c42", listOf(marca)))
        // La misma clave en otra HC no cuenta.
        assertFalse(esConsultaAbiertaDeOrtodoncia("odw-c40", listOf(marca.copy(especialidad = "clinica"))))
        assertFalse(esConsultaAbiertaDeOrtodoncia("odw-c40", emptyList()))
    }
}
