package com.salud360.especialidades.odontologia

import com.salud360.core.data.hcgeneral.EstadoConfigHc
import com.salud360.core.data.odontologia.AccionDeEnvio
import com.salud360.core.data.odontologia.AccionOdontologia
import com.salud360.core.data.odontologia.CAMPO_CUOTA
import com.salud360.core.data.odontologia.CAMPO_VALOR_CENTAVOS
import com.salud360.core.data.odontologia.CuotaDelEnvio
import com.salud360.core.data.odontologia.DatoDelEnvio
import com.salud360.core.data.odontologia.TIPO_CUOTA
import com.salud360.core.data.odontologia.datosDeGenerar
import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.model.hc.RegistroClinico
import com.salud360.core.data.odontologia.EnvioOdontologia
import com.salud360.core.data.odontologia.EstadoEnvioOdontologia
import com.salud360.core.data.odontologia.TrabajoConSaldo
import com.salud360.core.data.odontologia.TrabajoPlan
import com.salud360.core.data.odontologia.TrabajoRealizado
import com.salud360.core.data.odontologia.resolverDefinicionOdontologia
import com.salud360.core.data.repos.Radiografia
import com.salud360.core.model.especialidad.PerfilHc
import com.salud360.core.model.especialidad.PestaniaPerfil
import com.salud360.core.model.especialidad.SeccionPerfil
import com.salud360.core.model.especialidad.TipoConsultaHc.CONSULTA
import com.salud360.core.model.hc.Archivo
import com.salud360.core.model.hc.Consulta
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 107 (T7; RF-21, RF-22, RF-24, RF-25, RF-33): la lista del contador de la cabecera con las filas del dispositivo: cada envío
 * toma su dato de la fila que muestra la sección (aunque la sección no se vea) y, sin la fila (una baja, otra ficha), lo que lleva el
 * envío. Con el catálogo de la app; datos inventados.
 */
class ListaDelContadorTest {
    private val rechazado = EstadoEnvioOdontologia.Rechazado("The fecha field is required.")
    private val conflicto = EstadoEnvioOdontologia.Conflicto("7")

    private fun envio(
        clave: String, accion: AccionOdontologia, datoId: String, orden: Long,
        estado: EstadoEnvioOdontologia = rechazado, datos: Map<String, String> = emptyMap(),
    ) = EnvioOdontologia(clave, accion, "p1", datoId, "odw-c42", datos, orden, estado)

    private val fecha = LocalDate(2026, 3, 9)
    private val filas = FilasDelPaciente(
        plan = listOf(TrabajoPlan("odp-plan-1", fecha, "Conducto 36", completado = false, alta = 1)),
        trabajos = listOf(TrabajoConSaldo(TrabajoRealizado("odw-tr-5", fecha, "Extracción", debe = 1_500_000, haber = 50_000, alta = 2), 0)),
        radiografias = listOf(
            Radiografia("odw-rx-1", "", "", 3, Archivo("a1", "p1", seccion = "odo_radiografias", nombre = "panoramica.zip", mime = "application/zip")),
            Radiografia("odw-rx-2", "Periapical", "", 4, Archivo("a2", "p1", seccion = "odo_radiografias", nombre = "p.jpg", mime = "image/jpeg")),
        ),
        consultas = listOf(Consulta("odp-c1", "p1", "tobb-m1", "odontologia", "consulta", fecha)),
    )

    private fun perfil(vararg ids: String) = PerfilHc(
        3, "Perfil de prueba", listOf(PestaniaPerfil("Consulta", ids.map { SeccionPerfil(it, it, setOf(CONSULTA)) })),
    )

    private fun conPerfil(vararg ids: String) = resolverDefinicionOdontologia(catalogoHcOdontologia, EstadoConfigHc.ConPerfil(perfil(*ids)))

    // ---- El dato de cada envío, buscado en el dispositivo ----

    @Test
    fun cada_envio_toma_su_fila_del_dispositivo() {
        assertEquals(
            DatoDelEnvio.FilaDelPlan(fecha, "Conducto 36"),
            datoDelEnvio(envio("k1", AccionOdontologia.PLAN_TEXTO, "odp-plan-1", 1), filas),
        )
        assertEquals(
            DatoDelEnvio.FilaDelTrabajo(fecha, "Extracción", 1_500_000, 50_000),
            datoDelEnvio(envio("k2", AccionOdontologia.TRABAJO_EDITAR, "odw-tr-5", 2), filas),
        )
        assertEquals(
            DatoDelEnvio.Radiografia("", "panoramica.zip"),
            datoDelEnvio(envio("k3", AccionOdontologia.RADIOGRAFIA_BAJA, "odw-rx-1", 3), filas),
        )
        assertEquals(DatoDelEnvio.Consulta(fecha), datoDelEnvio(envio("k4", AccionOdontologia.CONSULTA_ALTA, "odp-c1", 4), filas))
    }

    @Test
    fun sin_la_fila_o_sin_dato_que_buscar_no_hay_dato() {
        assertNull(datoDelEnvio(envio("k1", AccionOdontologia.PLAN_BAJA, "odw-plan-9", 1), filas), "una baja ya no está en la lista")
        assertNull(datoDelEnvio(envio("k2", AccionOdontologia.TRABAJO_ALTA, "odp-plan-1", 2), filas), "solo busca en su sección")
        assertNull(datoDelEnvio(envio("k3", AccionOdontologia.ALERTA, "odw-alerta-7", 3), filas))
        assertNull(datoDelEnvio(envio("k4", AccionOdontologia.ODONTOGRAMA, "odw-odontograma-7", 4), filas))
        assertNull(datoDelEnvio(envio("k5", AccionOdontologia.FICHA, "ficha-1", 5), filas))
    }

    // ---- La lista del contador con las filas del dispositivo ----

    @Test
    fun la_lista_describe_con_la_fila_del_dispositivo_y_trae_las_acciones_de_su_estado() {
        val envios = listOf(
            envio("k1", AccionOdontologia.PLAN_TEXTO, "odp-plan-1", 1, datos = mapOf("trabajo_realizar" to "otro texto")),
            envio("k2", AccionOdontologia.TRABAJO_EDITAR, "odw-tr-5", 2, estado = conflicto),
            envio("k3", AccionOdontologia.RADIOGRAFIA_BAJA, "odw-rx-2", 3),
        )
        val lista = enviosQueNoSeVenDelPaciente(envios, conPerfil("odo_alerta_medica"), emptySet(), filas)
        assertEquals(listOf("odp-plan-1", "odw-tr-5", "odw-rx-2"), lista.map { it.datoId })
        assertEquals(listOf("Plan de Tratamiento", "Trabajo Realizado", "Radiografías"), lista.map { it.seccion })
        assertEquals("09/03/2026 · Conducto 36", lista[0].dato, "manda la fila del dispositivo, no lo que llevaba el envío")
        assertTrue(lista[1].dato.startsWith("09/03/2026 · Extracción · Debe "))
        assertEquals("Periapical", lista[2].dato)
        assertEquals(listOf(AccionDeEnvio.REINTENTAR, AccionDeEnvio.DESCARTAR), lista[0].acciones)
        assertEquals(listOf(AccionDeEnvio.VER_LO_DE_LA_WEB, AccionDeEnvio.ENVIAR_IGUAL), lista[1].acciones)
    }

    @Test
    fun lo_que_se_ve_en_su_seccion_no_entra_y_tampoco_lo_pendiente() {
        val envios = listOf(
            envio("k1", AccionOdontologia.PLAN_TEXTO, "odp-plan-1", 1),
            envio("k2", AccionOdontologia.TRABAJO_EDITAR, "odw-tr-5", 2, estado = EstadoEnvioOdontologia.Pendiente),
        )
        assertTrue(enviosQueNoSeVenDelPaciente(envios, conPerfil("odo_plan_tratamiento", "odo_trabajo_realizado"), emptySet(), filas).isEmpty())
        val ocultoElPlan = enviosQueNoSeVenDelPaciente(envios, conPerfil("odo_plan_tratamiento"), setOf("odo_plan_tratamiento"), filas)
        assertEquals(listOf("odp-plan-1"), ocultoElPlan.map { it.datoId }, "lo oculto entra; lo pendiente solo se cuenta")
    }

    @Test
    fun sin_perfil_entra_todo_y_con_la_definicion_fija_nada() {
        val envios = listOf(envio("k1", AccionOdontologia.ALERTA, "odw-alerta-7", 1))
        val sinPerfil = resolverDefinicionOdontologia(catalogoHcOdontologia, EstadoConfigHc.SinPerfil)
        assertEquals(listOf("Alerta médica"), enviosQueNoSeVenDelPaciente(envios, sinPerfil, emptySet(), filas).map { it.dato })
        assertTrue(enviosQueNoSeVenDelPaciente(envios, null, emptySet(), filas).isEmpty(), "sin URL de odontología, como hoy")
    }

    // ---- Spec 108 (A7; RF-32, RF-33): ortodoncia ----

    private fun cuota(id: String, texto: String, fecha: LocalDate?, valorCentavos: String?) = RegistroClinico(
        id, "p1", "odw-c42", OdontologiaRepository.ESPECIALIDAD, TIPO_CUOTA, fecha,
        buildMap {
            put(CAMPO_CUOTA, texto)
            valorCentavos?.let { put(CAMPO_VALOR_CENTAVOS, it) }
        },
    )

    private val conCuotas = filas.copy(
        cuotas = listOf(cuota("odw-q5", "Cuota 2", fecha, "150050"), cuota("odp-q1", "Cuota adicional", null, null)),
    )

    @Test
    fun cada_cuota_toma_su_fila_del_dispositivo() {
        listOf(AccionOdontologia.CUOTA_ALTA, AccionOdontologia.CUOTA_EDITAR, AccionOdontologia.CUOTA_BAJA).forEach { a ->
            assertEquals(DatoDelEnvio.Cuota(fecha, "Cuota 2", 150050), datoDelEnvio(envio("k", a, "odw-q5", 1), conCuotas))
        }
        assertEquals(DatoDelEnvio.Cuota(null, "Cuota adicional", null), datoDelEnvio(envio("k", AccionOdontologia.CUOTA_ALTA, "odp-q1", 1), conCuotas))
        assertNull(datoDelEnvio(envio("k", AccionOdontologia.CUOTA_BAJA, "odw-q9", 1), conCuotas), "una baja ya no está en la lista")
        assertNull(datoDelEnvio(envio("k", AccionOdontologia.PLAN_TEXTO, "odw-q5", 1), conCuotas), "solo busca en su sección")
        // El «Generar» y las secciones de una fila se describen sin buscar.
        assertNull(datoDelEnvio(envio("k", AccionOdontologia.CUOTAS_GENERAR, "odp-g1", 1), conCuotas))
        assertNull(datoDelEnvio(envio("k", AccionOdontologia.HISTORIA_MEDICA, "odw-odo_historia_medica-9", 1), conCuotas))
    }

    @Test
    fun la_lista_describe_las_secciones_de_ortodoncia_y_sus_cuotas() {
        val generadas = datosDeGenerar(
            listOf(
                CuotaDelEnvio("odp-qa", mapOf("cuota" to "Cuota 1", "valor" to "1000.00", "fecha" to "2026-04-09")),
                CuotaDelEnvio("odp-qb", mapOf("cuota" to "Cuota 2", "valor" to "1000.00", "fecha" to "2026-05-09")),
            ),
        )
        val envios = listOf(
            envio("k1", AccionOdontologia.EXAMEN_CLINICO, "odw-odo_examen_clinico-9", 1),
            envio("k2", AccionOdontologia.CUOTA_EDITAR, "odw-q5", 2, estado = conflicto, datos = mapOf("valor" to "999.00")),
            envio("k3", AccionOdontologia.CUOTAS_GENERAR, "odp-g1", 3, datos = generadas),
            envio("k4", AccionOdontologia.CUOTA_BAJA, "odw-q9", 4),
        )
        val lista = enviosQueNoSeVenDelPaciente(envios, conPerfil("odo_alerta_medica"), emptySet(), conCuotas)
        assertEquals(listOf("Examen clínico", "Plan de pagos", "Plan de pagos", "Plan de pagos"), lista.map { it.seccion })
        assertEquals(
            listOf("Examen clínico", "09/03/2026 · Cuota 2 · Valor 1500,50", "2 cuotas · del 09/04/2026 al 09/05/2026", "Plan de pagos"),
            lista.map { it.dato },
        )
        // Con el plan de pagos a la vista, sus envíos se resuelven desde cada cuota.
        assertEquals(listOf("odw-odo_examen_clinico-9"), enviosQueNoSeVenDelPaciente(envios, conPerfil(TIPO_CUOTA), emptySet(), conCuotas).map { it.datoId })
    }
}
