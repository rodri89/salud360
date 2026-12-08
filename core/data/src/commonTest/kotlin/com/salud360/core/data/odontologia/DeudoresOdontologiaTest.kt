package com.salud360.core.data.odontologia

import com.salud360.core.data.network.hc.DeudorDto
import com.salud360.core.data.network.hc.DeudoresDto
import com.salud360.core.data.repos.OdontologiaBackend
import com.salud360.core.model.auth.Rol
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.EstadoConsulta
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Reglas puras de Deudores de odontología (spec 103, T6): el listado de la web en centavos, orden, total, búsqueda, «N de M»,
 * marca de pendientes, fila del médico, «De tus trabajos», cuándo volver a pedir y la última consulta. Datos inventados.
 */
class DeudoresOdontologiaTest {
    private fun d(ficha: Long, apellido: String, nombre: String, saldo: Long, dni: String = "9900060$ficha", telefono: String = "") =
        Deudor(ficha, apellido, nombre, dni, telefono, saldo, null)

    // ---------- Lo que llega de la web (RF-12, RF-15, RF-17, RF-42) ----------

    @Test
    fun el_listado_de_la_web_pasa_a_centavos_y_una_respuesta_dudosa_no_sirve() {
        val dto = DeudoresDto(
            listOf(
                DeudorDto(5, "PRUEBA C", "DOS", "99000602", "", "1300.50", "2026-10-05"),
                DeudorDto(4, "PRUEBA B", "UNO", "99000601", "2910000000", "700.00", null),
            ),
            cantidad = 2, total = "2000.50", incompleta = false,
        )
        val l = listadoDeLaWeb(dto, actualizado = 7L)!!
        assertEquals(Deudor(5, "PRUEBA C", "DOS", "99000602", "", 130050, LocalDate(2026, 10, 5)), l.deudores.first())
        assertNull(l.deudores[1].fechaUltimoTrabajo)
        assertEquals(200050L to 2, l.total to l.cantidad)
        assertEquals(7L, l.actualizado)
        assertNull(listadoDeLaWeb(dto.copy(total = "mucho"), 7L), "total que no se entiende")
        assertNull(listadoDeLaWeb(dto.copy(deudores = dto.deudores + DeudorDto(6, saldo = "x")), 7L), "saldo que no se entiende")
    }

    // ---------- Orden y total (RF-13 a RF-15) ----------

    @Test
    fun de_mayor_a_menor_deuda_y_a_igual_saldo_por_apellido_y_nombre() {
        val l = ordenarDeudores(listOf(d(1, "PRUEBA B", "UNO", 70000), d(2, "PRUEBA C", "DOS", 130050), d(3, "PRUEBA A", "EMPATE", 70000), d(4, "PRUEBA A", "ALFA", 70000)))
        assertEquals(listOf(2L, 4L, 3L, 1L), l.map { it.fichaId })
    }

    @Test
    fun los_montos_con_dos_decimales_y_coma() {
        assertEquals("2740,50", textoDeMontoDeDeudores(274050))
        assertEquals("0,01", textoDeMontoDeDeudores(1))
    }

    // ---------- Búsqueda y «N de M» (RF-20, RF-21) ----------

    @Test
    fun busca_por_nombre_apellido_o_dni_sin_mayusculas_tildes_ni_puntos() {
        val l = listOf(d(1, "PÉREZ", "JOSÉ", 1, dni = "30111222"), d(2, "GÓMEZ", "ANA MARÍA", 1, dni = "99000602"))
        assertEquals(listOf(1L), filtrarDeudores(l, "perez").map { it.fichaId })
        assertEquals(listOf(2L), filtrarDeudores(l, "ana maria").map { it.fichaId })
        assertEquals(listOf(2L), filtrarDeudores(l, "gomez ana").map { it.fichaId })
        assertEquals(listOf(1L), filtrarDeudores(l, "30.111.222").map { it.fichaId })
        assertEquals(listOf(1L), filtrarDeudores(l, "30 111").map { it.fichaId })
        assertEquals(l, filtrarDeudores(l, "  "))
        assertTrue(filtrarDeudores(l, "zzz").isEmpty())
        assertEquals("1 de 2 deudores", textoNdeM(1, 2))
    }

    @Test
    fun los_textos_de_la_pantalla() {
        assertEquals("No hay pacientes con saldo pendiente.", TextosDeudores.SIN_DEUDORES)
        assertEquals("No hay deudores que coincidan con la búsqueda", TextosDeudores.SIN_COINCIDENCIAS)
        assertEquals("Se muestran los 1000 de mayor deuda", TextosDeudores.TOPE)
        assertEquals("Hay cambios sin enviar", TextosDeudores.CAMBIOS_SIN_ENVIAR)
        // 1 de diciembre de 2026 a las 21:05 UTC = 18:05 en Argentina.
        assertEquals("Actualizado el 01/12/2026 18:05", textoActualizado(1_796_159_100_000L))
    }

    // ---------- Fila del médico (RF-36) ----------

    private val medico = "tobb-m43"

    @Test
    fun la_fila_es_del_medico_por_la_marca_de_la_web_para_ese_medico() {
        val consultas = setOf("odp-c1", "odw-c42")
        fun campos(vararg p: Pair<String, String>) = mapOf(*p)
        val marcaSi = campos(OdontologiaBackend.CAMPO_DEL_MEDICO to "1", OdontologiaBackend.CAMPO_DEL_MEDICO_DE to medico)
        val marcaNo = campos(OdontologiaBackend.CAMPO_DEL_MEDICO to "0", OdontologiaBackend.CAMPO_DEL_MEDICO_DE to medico)
        val deOtro = campos(OdontologiaBackend.CAMPO_DEL_MEDICO to "1", OdontologiaBackend.CAMPO_DEL_MEDICO_DE to "tobb-m99")
        assertEquals(true, filaEsDelMedico("odw-t1", "odw-c42", marcaSi, medico, consultas))
        assertEquals(false, filaEsDelMedico("odw-t1", "odw-c42", marcaNo, medico, consultas))
        assertNull(filaEsDelMedico("odw-t1", "odw-c42", deOtro, medico, consultas), "la marca de otro médico no se hereda")
        assertNull(filaEsDelMedico("odw-t1", "odw-c42", emptyMap(), medico, consultas), "web vieja: no se sabe")
        // Creada en el dispositivo y sin confirmar: por su consulta.
        assertEquals(true, filaEsDelMedico("odp-t1", "odp-c1", emptyMap(), medico, consultas))
        assertEquals(false, filaEsDelMedico("odp-t1", "odw-c50", emptyMap(), medico, consultas))
        assertEquals(false, filaEsDelMedico("odp-t1", null, emptyMap(), medico, consultas))
    }

    private fun t(id: String, fecha: String, debe: Long, haber: Long, alta: Long) =
        TrabajoRealizado(id, LocalDate.parse(fecha), "x", debe, haber, alta)

    @Test
    fun de_tus_trabajos_suma_solo_las_filas_del_medico_y_no_se_muestra_sin_ninguna_o_con_web_vieja() {
        val filas = listOf(
            FilaDelMedico(t("odw-t1", "2026-11-01", 100000, 0, 1), true),
            FilaDelMedico(t("odw-t2", "2026-11-10", 0, 30000, 2), true),
            FilaDelMedico(t("odw-t3", "2026-11-11", 500000, 0, 3), false),
        )
        assertEquals(70000L, deTusTrabajos(filas))
        assertNull(deTusTrabajos(filas.filter { !it.delMedico!! }), "sin filas del médico: no se muestra")
        assertNull(deTusTrabajos(emptyList()))
        assertNull(deTusTrabajos(filas + FilaDelMedico(t("odw-t4", "2026-11-12", 1, 0, 4), null)), "web vieja")
    }

    // ---------- Pendientes y volver (RF-33, RF-34) ----------

    private fun envio(clave: String, accion: AccionOdontologia, dato: String, estado: EstadoEnvioOdontologia = EstadoEnvioOdontologia.Pendiente) =
        EnvioOdontologia(clave, accion, "p1", dato, "odw-c42", orden = 1, estado = estado)

    @Test
    fun la_marca_de_cambios_sin_enviar_es_solo_de_filas_del_medico_y_no_descartadas() {
        val delMedico = setOf("odw-t1", "odp-t9")
        assertTrue(hayCambiosSinEnviar(listOf(envio("k", AccionOdontologia.TRABAJO_EDITAR, "odw-t1")), delMedico))
        assertTrue(hayCambiosSinEnviar(listOf(envio("k", AccionOdontologia.TRABAJO_ALTA, "odp-t9", EstadoEnvioOdontologia.Rechazado("x"))), delMedico))
        assertFalse(hayCambiosSinEnviar(listOf(envio("k", AccionOdontologia.TRABAJO_EDITAR, "odw-t1", EstadoEnvioOdontologia.Descartado)), delMedico))
        assertFalse(hayCambiosSinEnviar(listOf(envio("k", AccionOdontologia.TRABAJO_EDITAR, "odw-t3")), delMedico), "de otro médico")
        assertFalse(hayCambiosSinEnviar(listOf(envio("k", AccionOdontologia.ALERTA, "odw-t1")), delMedico), "no es del trabajo realizado")
    }

    @Test
    fun al_volver_se_pide_de_nuevo_si_la_web_confirmo_algun_trabajo_y_si_no_rige_el_minuto() {
        val antes = listOf(envio("k1", AccionOdontologia.TRABAJO_ALTA, "odp-t1"), envio("k2", AccionOdontologia.ALERTA, "odw-alerta-7"))
        assertTrue(seConfirmoAlgunTrabajo(antes, antes.drop(1)))
        assertFalse(seConfirmoAlgunTrabajo(antes, antes.take(1)), "solo salió la alerta")
        assertFalse(seConfirmoAlgunTrabajo(antes, antes))
        val descartado = listOf(envio("k1", AccionOdontologia.TRABAJO_ALTA, "odp-t1", EstadoEnvioOdontologia.Descartado))
        assertFalse(seConfirmoAlgunTrabajo(descartado, emptyList()), "lo descartado no se confirmó")
        assertTrue(puedePedirDeudores(ultimoPedido = null, ahora = 0, forzado = false))
        assertFalse(puedePedirDeudores(ultimoPedido = 1_000, ahora = 60_999, forzado = false))
        assertTrue(puedePedirDeudores(ultimoPedido = 1_000, ahora = 61_000, forzado = false))
        assertTrue(puedePedirDeudores(ultimoPedido = 1_000, ahora = 2_000, forzado = true), "«Actualizar»")
    }

    // ---------- Tocar un deudor (RF-30, RF-31) ----------

    @Test
    fun la_ultima_consulta_es_la_primera_de_la_lista_de_la_hc_y_sin_ninguna_la_hc() {
        fun c(id: String, fecha: LocalDate) = Consulta(id, "p1", medico, "odontologia", OdontologiaBackend.TIPO_CONSULTA, fecha, EstadoConsulta.CERRADA)
        val vinculado = listOf(com.salud360.core.model.pacientes.PacienteExtra("p1", "odontologia", com.salud360.core.data.repos.PacientesHcRepository.EXTRA_HC_PACIENTE_ID, "7"))
        val consultas = listOf(c("odw-c40", LocalDate(2026, 10, 1)), c("odw-c43", LocalDate(2026, 11, 20)), c("odw-c42", LocalDate(2026, 11, 20)))
        assertEquals("odw-c43", ultimaConsultaDelDeudor(consultas, medico, vinculado)?.id)
        assertNull(ultimaConsultaDelDeudor(emptyList(), medico, vinculado))
        assertNull(ultimaConsultaDelDeudor(listOf(c("odw-c40", LocalDate(2026, 10, 1)).copy(medicoId = "otro")), medico, vinculado))
    }

    // ---------- Una fila por paciente (spec 009, RF-22) ----------

    private fun listado(vararg deudores: Deudor) =
        ListadoDeDeudores(ordenarDeudores(deudores.toList()), deudores.size, deudores.sumOf { it.saldo }, false, 7L)

    @Test
    fun el_principal_y_su_satelite_van_en_una_fila_con_el_saldo_sumado() {
        val l = listado(
            d(5, "PRUEBA", "ANA", 130050).copy(fechaUltimoTrabajo = LocalDate(2026, 10, 5)),
            d(6, "PRUEBA", "ANITA", 20000).copy(fechaUltimoTrabajo = LocalDate(2026, 11, 1)),
            d(4, "PRUEBA B", "UNO", 70000),
        )
        val a = agruparDeudores(l, registroDeFicha = mapOf(5L to "p-1", 6L to "p-6", 4L to "p-4"), principalDe = mapOf("p-6" to "p-1"))
        assertEquals(listOf(5L, 4L), a.deudores.map { it.fichaId }, "la fila es la de la ficha del principal")
        assertEquals(150050L, a.deudores.first().saldo)
        assertEquals("ANA", a.deudores.first().nombre, "con los datos del principal")
        assertEquals(LocalDate(2026, 11, 1), a.deudores.first().fechaUltimoTrabajo, "el último trabajo de cualquiera de las dos")
        assertEquals(2, a.cantidad, "la cantidad coincide con las filas")
        assertEquals(l.total, a.total)
        assertEquals(l.actualizado to l.incompleta, a.actualizado to a.incompleta)
    }

    @Test
    fun sin_la_ficha_del_principal_la_fila_es_la_de_mayor_saldo_y_se_reordena() {
        val l = listado(d(6, "PRUEBA", "S1", 100), d(7, "PRUEBA", "S2", 300), d(4, "PRUEBA B", "UNO", 350))
        val a = agruparDeudores(l, mapOf(6L to "p-6", 7L to "p-7", 4L to "p-4"), mapOf("p-6" to "p-1", "p-7" to "p-1"))
        assertEquals(listOf(7L to 400L, 4L to 350L), a.deudores.map { it.fichaId to it.saldo })
    }

    @Test
    fun sin_satelites_ni_registros_el_listado_queda_igual() {
        val l = listado(d(5, "PRUEBA", "ANA", 100), d(4, "PRUEBA B", "UNO", 50))
        assertEquals(l, agruparDeudores(l, mapOf(5L to "p-1"), emptyMap()))
        assertEquals(l, agruparDeudores(l, emptyMap(), emptyMap()))
        val a = agruparDeudores(l, mapOf(5L to "p-1", 4L to "p-4"), mapOf("p-4" to "p-1"))
        assertEquals(a, agruparDeudores(a, mapOf(5L to "p-1", 4L to "p-4"), mapOf("p-4" to "p-1")), "agrupar dos veces no cambia nada")
    }

    // ---------- Entrada de menú (RF-1, T10) ----------

    @Test
    fun deudores_solo_para_el_medico_con_odontologia_y_con_la_web_de_odontologia() {
        assertTrue(puedeVerDeudores(Rol.MEDICO, listOf("clinica", "odontologia"), conWebDeOdontologia = true))
        assertFalse(puedeVerDeudores(Rol.MEDICO, listOf("clinica"), conWebDeOdontologia = true), "sin odontología habilitada")
        assertFalse(puedeVerDeudores(Rol.MEDICO, listOf("odontologia"), conWebDeOdontologia = false), "sin URL de odontología")
        assertFalse(puedeVerDeudores(Rol.SECRETARIA, listOf("odontologia"), conWebDeOdontologia = true))
        assertFalse(puedeVerDeudores(Rol.ADMIN, listOf("odontologia"), conWebDeOdontologia = true))
    }
}
