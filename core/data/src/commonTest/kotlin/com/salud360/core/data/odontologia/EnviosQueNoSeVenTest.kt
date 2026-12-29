package com.salud360.core.data.odontologia

import com.salud360.core.data.hcgeneral.DefinicionResuelta
import com.salud360.core.data.hcgeneral.EstadoConfigHc
import com.salud360.core.model.especialidad.CatalogoHc
import com.salud360.core.model.especialidad.EspecialidadDefinition
import com.salud360.core.model.especialidad.PerfilHc
import com.salud360.core.model.especialidad.PestaniaPerfil
import com.salud360.core.model.especialidad.SeccionCatalogo
import com.salud360.core.model.especialidad.SeccionDef
import com.salud360.core.model.especialidad.SeccionPerfil
import com.salud360.core.model.especialidad.SeccionesComunes
import com.salud360.core.model.especialidad.TipoConsultaDef
import com.salud360.core.model.especialidad.TipoConsultaHc.CONSULTA
import com.salud360.core.model.especialidad.TipoSeccion
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Spec 107 (T6): la lista del contador de envíos con lo que no se ve (RF-20 a RF-25, RF-33): qué entra (rechazados o en
 * conflicto de secciones fuera del perfil u ocultas; lo pendiente solo se cuenta), cómo se describe cada dato (RF-22), sus
 * acciones (las de la 104), vacía = como hoy, sin lista en la vista sin consulta y el médico sin perfil. El catálogo imita al
 * de la app (`catalogoHcOdontologia`).
 */
class EnviosQueNoSeVenTest {
    private fun seccion(id: String, titulo: String) =
        SeccionDef(id, titulo, TipoSeccion.CUSTOM, renderKey = id, inicialmenteExpandida = false)

    private val base = EspecialidadDefinition(
        codigo = "odontologia",
        nombre = "Odontología",
        nombreLegacy = "hc_odontologia",
        tiposConsulta = listOf(
            TipoConsultaDef(
                "consulta", "Consulta", "control",
                pestanias = listOf(SeccionesComunes.DATOS_PACIENTE),
                secciones = listOf("odo_alerta_medica", "odo_radiografias", "odo_odontograma", "odo_plan_tratamiento", "odo_trabajo_realizado"),
            ),
        ),
        secciones = listOf(
            seccion("odo_alerta_medica", "Alerta Médica"),
            seccion("odo_radiografias", "Radiografías"),
            seccion("odo_odontograma", "Odontograma"),
            seccion("odo_plan_tratamiento", "Plan de Tratamiento"),
            seccion("odo_trabajo_realizado", "Trabajo Realizado"),
            // Spec 108: las de ortodoncia (catálogo de la 105).
            seccion(TIPO_HISTORIA_MEDICA, TextosOrtodoncia.HISTORIA_MEDICA),
            seccion(TIPO_EXAMEN_CLINICO, TextosOrtodoncia.EXAMEN_CLINICO),
            seccion(TIPO_EXAMEN_INTRABUCAL, TextosOrtodoncia.EXAMEN_INTRABUCAL),
            seccion(TIPO_CUOTA, TextosOrtodoncia.PLAN_DE_PAGOS),
        ),
    )
    private val catalogo = CatalogoHc(base = base, secciones = base.secciones.map { SeccionCatalogo(it) }, muestraFueraDelPerfil = false)

    private fun perfil(vararg secciones: Pair<String, String>) = PerfilHc(
        id = 3, nombre = "Odontología general",
        pestanias = listOf(PestaniaPerfil("Consulta", secciones.map { (id, nombre) -> SeccionPerfil(id, nombre, setOf(CONSULTA)) })),
    )

    private fun conPerfil(p: PerfilHc) = resolverDefinicionOdontologia(catalogo, EstadoConfigHc.ConPerfil(p))
    private val sinPerfil = resolverDefinicionOdontologia(catalogo, EstadoConfigHc.SinPerfil)

    /** Perfil con alerta y odontograma (renombrados): plan, trabajo y radiografías quedan afuera. */
    private val alertaYOdontograma = conPerfil(perfil("odo_alerta_medica" to "Alerta", "odo_odontograma" to "Dientes"))

    private val rechazado = EstadoEnvioOdontologia.Rechazado("The fecha field is required.")
    private val conflicto = EstadoEnvioOdontologia.Conflicto("7")

    private fun envio(
        clave: String, accion: AccionOdontologia, datoId: String, orden: Long,
        estado: EstadoEnvioOdontologia = EstadoEnvioOdontologia.Pendiente, consultaId: String? = "odw-c42",
        datos: Map<String, String> = emptyMap(),
    ) = EnvioOdontologia(clave, accion, "p1", datoId, consultaId, datos, orden, estado)

    private val sinDatos: (EnvioOdontologia) -> DatoDelEnvio? = { null }

    // ---- Sección de cada envío ----

    @Test
    fun cada_accion_es_de_la_seccion_del_catalogo_con_los_ids_odo() {
        assertEquals("odo_alerta_medica", seccionDelEnvio(AccionOdontologia.ALERTA))
        assertEquals("odo_odontograma", seccionDelEnvio(AccionOdontologia.ODONTOGRAMA))
        listOf(AccionOdontologia.PLAN_ALTA, AccionOdontologia.PLAN_FECHA, AccionOdontologia.PLAN_COMPLETADO, AccionOdontologia.PLAN_TEXTO, AccionOdontologia.PLAN_BAJA)
            .forEach { assertEquals("odo_plan_tratamiento", seccionDelEnvio(it)) }
        listOf(AccionOdontologia.TRABAJO_ALTA, AccionOdontologia.TRABAJO_EDITAR, AccionOdontologia.TRABAJO_BAJA)
            .forEach { assertEquals("odo_trabajo_realizado", seccionDelEnvio(it)) }
        listOf(AccionOdontologia.RADIOGRAFIA_ALTA, AccionOdontologia.RADIOGRAFIA_BAJA).forEach { assertEquals("odo_radiografias", seccionDelEnvio(it)) }
        // Spec 104 (RF-75b): el completado de la ficha se resuelve con la alerta, la primera tarjeta.
        assertEquals("odo_alerta_medica", seccionDelEnvio(AccionOdontologia.COMPLETAR_FICHA))
        // El alta de la consulta y la de la ficha no son de ninguna sección.
        assertEquals(null, seccionDelEnvio(AccionOdontologia.CONSULTA_ALTA))
        assertEquals(null, seccionDelEnvio(AccionOdontologia.FICHA))
    }

    // ---- Qué entra (RF-20, RF-21, RF-24) ----

    @Test
    fun entran_los_rechazados_y_en_conflicto_de_secciones_fuera_del_perfil() {
        val envios = listOf(
            envio("k1", AccionOdontologia.PLAN_TEXTO, "odw-p5", 1, rechazado),
            envio("k2", AccionOdontologia.TRABAJO_EDITAR, "odw-t9", 2, conflicto),
            envio("k3", AccionOdontologia.ALERTA, "odw-alerta", 3, rechazado),
        )
        val lista = enviosParaElContador(envios, setOf("odo_alerta_medica", "odo_odontograma"))
        assertEquals(listOf("k1", "k2"), lista.map { it.clave })
    }

    @Test
    fun lo_pendiente_enviandose_o_en_espera_solo_se_cuenta() {
        // RF-20, RF-24: siguen saliendo como la 104 y se cuentan en el contador, pero no van a la lista.
        val envios = listOf(
            envio("k1", AccionOdontologia.PLAN_TEXTO, "odw-p5", 1),
            envio("k2", AccionOdontologia.TRABAJO_EDITAR, "odw-t9", 2, EstadoEnvioOdontologia.Enviando),
            envio("k3", AccionOdontologia.RADIOGRAFIA_BAJA, "odw-r3", 3, EstadoEnvioOdontologia.EnEspera(MOTIVO_SIN_CONEXION, porPermiso = false)),
            envio("k4", AccionOdontologia.PLAN_BAJA, "odw-p6", 4, EstadoEnvioOdontologia.Descartado),
        )
        assertEquals(emptyList(), enviosParaElContador(envios, emptySet()))
        assertEquals(3, pendientesDelPaciente(envios))
    }

    @Test
    fun entran_tambien_los_de_secciones_que_el_medico_oculto() {
        // RF-20, RF-21: oculta para sí = no se ve, aunque esté en el perfil.
        val envios = listOf(envio("k1", AccionOdontologia.ODONTOGRAMA, "odw-odontograma", 1, rechazado))
        val lista = listaDelContador(envios, alertaYOdontograma, ocultas = setOf("odo_odontograma"), catalogo, datoDe = sinDatos)
        assertEquals(listOf("odw-odontograma"), lista.map { it.datoId })
        // Visible de nuevo: se resuelve desde su fila, como la 104, y sale de la lista.
        assertEquals(emptyList(), listaDelContador(envios, alertaYOdontograma, ocultas = emptySet(), catalogo, datoDe = sinDatos))
    }

    @Test
    fun un_elemento_por_dato_con_el_estado_que_muestra_el_dato() {
        // Las acciones de la 104 van por dato (todas sus claves rechazadas o en conflicto): un solo elemento, con el estado más
        // importante (el conflicto antes que el rechazo), en el orden del primer envío.
        val envios = listOf(
            envio("k1", AccionOdontologia.TRABAJO_ALTA, "odw-t1", 1, rechazado),
            envio("k2", AccionOdontologia.PLAN_FECHA, "odw-p5", 2, rechazado),
            envio("k3", AccionOdontologia.PLAN_TEXTO, "odw-p5", 3, conflicto),
        )
        val lista = enviosParaElContador(envios, emptySet())
        assertEquals(listOf("odw-t1", "odw-p5"), lista.map { it.datoId })
        assertEquals(conflicto, lista[1].estado)
    }

    @Test
    fun el_completado_de_la_ficha_entra_si_la_alerta_no_se_ve() {
        val completado = envio("k1", AccionOdontologia.COMPLETAR_FICHA, "p1", 1, rechazado, consultaId = null)
        assertEquals(listOf("k1"), enviosParaElContador(listOf(completado), setOf("odo_odontograma")).map { it.clave })
        assertEquals(emptyList(), enviosParaElContador(listOf(completado), setOf("odo_alerta_medica")))
    }

    @Test
    fun el_alta_de_la_consulta_entra_si_nada_de_lo_que_cuelga_de_ella_se_ve() {
        // RF-16 de la 104: el alta rechazada se reintenta desde lo que cuelga de ella. Si todo eso está fuera del perfil (o no hay
        // nada), solo queda la lista del contador.
        val alta = envio("k1", AccionOdontologia.CONSULTA_ALTA, "odp-c1", 1, rechazado, consultaId = null)
        val plan = envio("k2", AccionOdontologia.PLAN_ALTA, "odp-p1", 2, EstadoEnvioOdontologia.Rechazado(MOTIVO_CONSULTA_NO_CREADA), consultaId = "odp-c1")
        assertEquals(listOf("k1", "k2"), enviosParaElContador(listOf(alta, plan), setOf("odo_alerta_medica")).map { it.clave })
        assertEquals(listOf("k1"), enviosParaElContador(listOf(alta), setOf("odo_alerta_medica")).map { it.clave })
        // Con el plan a la vista, el alta se resuelve desde su fila (como la 104): nada en la lista.
        assertEquals(emptyList(), enviosParaElContador(listOf(alta, plan), setOf("odo_plan_tratamiento")))
    }

    @Test
    fun la_ficha_entra_si_nada_de_sus_consultas_se_ve() {
        val ficha = envio("odo:d:p1:ficha", AccionOdontologia.FICHA, "p1", 1, rechazado, consultaId = null)
        val alta = envio("k2", AccionOdontologia.CONSULTA_ALTA, "odp-c1", 2, EstadoEnvioOdontologia.Rechazado(MOTIVO_FICHA_NO_CREADA), consultaId = null, datos = mapOf(DATO_FICHA to "odo:d:p1:ficha"))
        val alerta = envio("k3", AccionOdontologia.ALERTA, "odw-alerta", 3, EstadoEnvioOdontologia.Rechazado(MOTIVO_FICHA_NO_CREADA), consultaId = "odp-c1")
        val envios = listOf(ficha, alta, alerta)
        assertEquals(listOf("odo:d:p1:ficha", "k2", "k3"), enviosParaElContador(envios, setOf("odo_odontograma")).map { it.clave })
        assertEquals(emptyList(), enviosParaElContador(envios, setOf("odo_alerta_medica")))
    }

    // ---- Descripción del dato (RF-22) ----

    @Test
    fun alerta_y_odontograma_por_su_nombre() {
        assertEquals("Alerta médica", descripcionDelEnvio(envio("k", AccionOdontologia.ALERTA, "odw-alerta", 1), null))
        assertEquals("Odontograma", descripcionDelEnvio(envio("k", AccionOdontologia.ODONTOGRAMA, "odw-odontograma", 1), null))
    }

    @Test
    fun radiografia_por_su_titulo_o_sin_titulo_por_el_nombre_del_archivo() {
        val r = envio("k", AccionOdontologia.RADIOGRAFIA_BAJA, "odw-r3", 1)
        assertEquals("Panorámica", descripcionDelEnvio(r, DatoDelEnvio.Radiografia("Panorámica", "pano.jpg")))
        assertEquals("pano.jpg", descripcionDelEnvio(r, DatoDelEnvio.Radiografia("  ", "pano.jpg")))
        // Sin la fila en el dispositivo, lo que lleva el alta.
        val alta = envio("k", AccionOdontologia.RADIOGRAFIA_ALTA, "odp-r1", 1, datos = mapOf("titulo" to "", "nombre" to "bite.png", "archivo_id" to "a1"))
        assertEquals("bite.png", descripcionDelEnvio(alta, null))
    }

    @Test
    fun fila_del_plan_por_su_fecha_y_su_texto() {
        val e = envio("k", AccionOdontologia.PLAN_COMPLETADO, "odw-p5", 1)
        assertEquals("05/03/2026 · Limpieza", descripcionDelEnvio(e, DatoDelEnvio.FilaDelPlan(LocalDate(2026, 3, 5), "Limpieza")))
        val alta = envio("k", AccionOdontologia.PLAN_ALTA, "odp-p1", 1, datos = mapOf("trabajo_realizar" to "Conducto", "fecha" to "2026-11-30"))
        assertEquals("30/11/2026 · Conducto", descripcionDelEnvio(alta, null))
    }

    @Test
    fun fila_del_trabajo_por_su_fecha_su_texto_debe_y_haber() {
        val e = envio("k", AccionOdontologia.TRABAJO_BAJA, "odw-t9", 1)
        assertEquals(
            "05/03/2026 · Extracción · Debe 1500,50 · Haber 0,00",
            descripcionDelEnvio(e, DatoDelEnvio.FilaDelTrabajo(LocalDate(2026, 3, 5), "Extracción", debe = 150050, haber = 0)),
        )
        val alta = envio(
            "k", AccionOdontologia.TRABAJO_ALTA, "odp-t1", 1,
            datos = mapOf("fecha" to "2026-03-05", "trabajo_realizado" to "Arreglo", "debe" to "0.00", "haber" to "-250.50"),
        )
        assertEquals("05/03/2026 · Arreglo · Debe 0,00 · Haber -250,50", descripcionDelEnvio(alta, null))
    }

    @Test
    fun alta_de_consulta_o_de_ficha() {
        val alta = envio("k", AccionOdontologia.CONSULTA_ALTA, "odp-c1", 1, consultaId = null)
        assertEquals("Consulta del 05/03/2026", descripcionDelEnvio(alta, DatoDelEnvio.Consulta(LocalDate(2026, 3, 5))))
        assertEquals("Consulta", descripcionDelEnvio(alta, null))
        assertEquals("Ficha del paciente", descripcionDelEnvio(envio("k", AccionOdontologia.FICHA, "p1", 1, consultaId = null), null))
        assertEquals("Ficha del paciente", descripcionDelEnvio(envio("k", AccionOdontologia.COMPLETAR_FICHA, "p1", 1, consultaId = null), null))
    }

    // ---- La lista armada (RF-21, RF-23, RF-24, RF-25, RF-33) ----

    @Test
    fun cada_elemento_con_el_nombre_por_defecto_de_la_seccion_el_dato_el_motivo_y_sus_acciones() {
        val envios = listOf(
            envio("k1", AccionOdontologia.PLAN_TEXTO, "odw-p5", 1, rechazado),
            envio("k2", AccionOdontologia.ODONTOGRAMA, "odw-odontograma", 2, conflicto),
        )
        val datos = mapOf("odw-p5" to DatoDelEnvio.FilaDelPlan(LocalDate(2026, 3, 5), "Limpieza"))
        val lista = listaDelContador(envios, conPerfil(perfil("odo_alerta_medica" to "Alerta")), emptySet(), catalogo, datoDe = { datos[it.datoId] })
        assertEquals(2, lista.size)
        with(lista[0]) {
            assertEquals("Plan de Tratamiento", seccion) // el del catálogo, no el del perfil
            assertEquals("05/03/2026 · Limpieza", dato)
            assertEquals("No se pudo enviar: The fecha field is required.", motivo)
            assertEquals(listOf(AccionDeEnvio.REINTENTAR, AccionDeEnvio.DESCARTAR), acciones)
        }
        with(lista[1]) {
            assertEquals("Odontograma", seccion)
            assertEquals("Odontograma", dato)
            assertEquals(TEXTO_CAMBIOS_MAS_NUEVOS, motivo)
            assertEquals(listOf(AccionDeEnvio.VER_LO_DE_LA_WEB, AccionDeEnvio.ENVIAR_IGUAL), acciones)
        }
    }

    @Test
    fun el_nombre_de_la_seccion_es_el_del_catalogo_aunque_el_perfil_la_renombre() {
        val envios = listOf(envio("k1", AccionOdontologia.ALERTA, "odw-alerta", 1, rechazado))
        val r = conPerfil(perfil("odo_alerta_medica" to "Alerta"))
        val lista = listaDelContador(envios, r, setOf("odo_alerta_medica"), catalogo, datoDe = sinDatos)
        assertEquals("Alerta Médica", lista.single().seccion)
    }

    @Test
    fun alta_de_consulta_o_de_ficha_sin_nombre_de_seccion() {
        val envios = listOf(envio("k1", AccionOdontologia.CONSULTA_ALTA, "odp-c1", 1, rechazado, consultaId = null))
        val lista = listaDelContador(envios, alertaYOdontograma, emptySet(), catalogo, datoDe = { DatoDelEnvio.Consulta(LocalDate(2026, 3, 5)) })
        assertEquals(null, lista.single().seccion)
        assertEquals("Consulta del 05/03/2026", lista.single().dato)
    }

    @Test
    fun sin_rechazados_ni_conflictos_que_no_se_vean_tocar_el_contador_no_abre_nada() {
        // RF-24: como hoy. Y la lista que queda vacía se cierra (mismo criterio).
        val envios = listOf(
            envio("k1", AccionOdontologia.PLAN_TEXTO, "odw-p5", 1),
            envio("k2", AccionOdontologia.ALERTA, "odw-alerta", 2, rechazado),
        )
        val lista = listaDelContador(envios, alertaYOdontograma, emptySet(), catalogo, datoDe = sinDatos)
        assertEquals(emptyList(), lista)
        assertFalse(abreLaListaDelContador(lista))
        assertTrue(abreLaListaDelContador(listaDelContador(listOf(envio("k1", AccionOdontologia.PLAN_TEXTO, "odw-p5", 1, rechazado)), alertaYOdontograma, emptySet(), catalogo, datoDe = sinDatos)))
    }

    @Test
    fun ver_lo_de_la_web_o_descartar_lo_saca_de_la_lista() {
        // RF-23: descarta (como la 104) y el envío sale de la lista; cuando no queda nada, se cierra.
        val antes = listOf(envio("k1", AccionOdontologia.TRABAJO_EDITAR, "odw-t9", 1, conflicto))
        assertEquals(listOf("odw-t9"), listaDelContador(antes, alertaYOdontograma, emptySet(), catalogo, datoDe = sinDatos).map { it.datoId })
        val despues = antes.map { it.copy(estado = EstadoEnvioOdontologia.Descartado) }
        val lista = listaDelContador(despues, alertaYOdontograma, emptySet(), catalogo, datoDe = sinDatos)
        assertEquals(emptyList(), lista)
        assertFalse(abreLaListaDelContador(lista))
    }

    @Test
    fun reintentar_lo_deja_fuera_de_la_lista_mientras_sale() {
        val despues = listOf(envio("k1", AccionOdontologia.PLAN_TEXTO, "odw-p5", 1, EstadoEnvioOdontologia.Pendiente))
        assertEquals(emptyList(), listaDelContador(despues, alertaYOdontograma, emptySet(), catalogo, datoDe = sinDatos))
    }

    @Test
    fun la_vista_sin_consulta_no_tiene_lista() {
        // RF-25: sigue como la 102, con candado; los envíos se resuelven desde cualquier consulta del paciente.
        val envios = listOf(envio("k1", AccionOdontologia.PLAN_TEXTO, "odw-p5", 1, rechazado))
        assertEquals(emptyList(), listaDelContador(envios, alertaYOdontograma, emptySet(), catalogo, enVistaSinConsulta = true, datoDe = sinDatos))
    }

    @Test
    fun el_medico_sin_perfil_ve_la_lista_con_todo() {
        // RF-33: todas sus secciones están «fuera del perfil».
        val envios = listOf(
            envio("k1", AccionOdontologia.ALERTA, "odw-alerta", 1, rechazado),
            envio("k2", AccionOdontologia.RADIOGRAFIA_ALTA, "odp-r1", 2, conflicto, datos = mapOf("titulo" to "Bite", "nombre" to "b.png")),
        )
        val lista = listaDelContador(envios, sinPerfil, emptySet(), catalogo, datoDe = sinDatos)
        assertEquals(listOf("Alerta médica", "Bite"), lista.map { it.dato })
    }

    @Test
    fun la_definicion_fija_no_tiene_lista() {
        // Sin URL de odontología (decisión del usuario, 2026-12-11) todo se ve como hoy; tampoco hay escritura a la web.
        val envios = listOf(envio("k1", AccionOdontologia.PLAN_TEXTO, "odw-p5", 1, rechazado))
        assertEquals(emptyList(), listaDelContador(envios, DefinicionResuelta.estatica(base), emptySet(), catalogo, datoDe = sinDatos))
        assertEquals(emptyList(), listaDelContador(envios, null, emptySet(), catalogo, datoDe = sinDatos))
    }

    @Test
    fun el_rechazado_de_un_paciente_sin_consultas_listadas_queda_en_la_cola() {
        // Caso límite: el médico sin perfil no tiene dónde tocar el contador. El envío no se pierde ni sale solo: sigue en la
        // cola (la lista no saca nada) y aparece en cuanto hay una consulta del paciente (o desde su fila, con perfil).
        val envios = listOf(envio("k1", AccionOdontologia.TRABAJO_ALTA, "odp-t1", 1, rechazado, datos = mapOf("fecha" to "2026-03-05", "trabajo_realizado" to "Arreglo", "debe" to "10.00", "haber" to "0.00")))
        assertEquals(emptyList(), planDeEnvio(envios, conPermisos = true).aEnviar)
        assertEquals(1, pendientesDelPaciente(envios))
        assertEquals(listOf("odp-t1"), listaDelContador(envios, sinPerfil, emptySet(), catalogo, datoDe = sinDatos).map { it.datoId })
        // Con perfil y la sección a la vista: se resuelve desde su fila.
        val conTrabajos = conPerfil(perfil("odo_trabajo_realizado" to "Trabajos"))
        assertEquals(emptyList(), listaDelContador(envios, conTrabajos, emptySet(), catalogo, datoDe = sinDatos))
    }

    @Test
    fun las_claves_de_cada_accion_son_las_de_la_104() {
        // «Reintentar» desde la lista hace lo mismo que desde la fila (RF-21): las claves del dato, con el alta de su consulta.
        val alta = envio("k1", AccionOdontologia.CONSULTA_ALTA, "odp-c1", 1, rechazado, consultaId = null)
        val plan = envio("k2", AccionOdontologia.PLAN_ALTA, "odp-p1", 2, EstadoEnvioOdontologia.Rechazado(MOTIVO_CONSULTA_NO_CREADA), consultaId = "odp-c1")
        val envios = listOf(alta, plan)
        val item = listaDelContador(envios, alertaYOdontograma, emptySet(), catalogo, datoDe = sinDatos).first { it.datoId == "odp-p1" }
        assertEquals(listOf("k1", "k2"), clavesDeLaAccion(item.datoId, envios, AccionDeEnvio.REINTENTAR))
    }

    // ---- Spec 108 (A7; RF-32, RF-33): los envíos de ortodoncia ----

    private fun cuotaDelGenerar(id: String, cuota: String, fecha: String) =
        CuotaDelEnvio(id, mapOf("cuota" to cuota, "valor" to "1000.00", "descripcion" to "", "extra" to "", "fecha" to fecha, "pagado" to "0"))

    @Test
    fun las_acciones_de_ortodoncia_son_de_su_seccion() {
        assertEquals(TIPO_HISTORIA_MEDICA, seccionDelEnvio(AccionOdontologia.HISTORIA_MEDICA))
        assertEquals(TIPO_EXAMEN_CLINICO, seccionDelEnvio(AccionOdontologia.EXAMEN_CLINICO))
        assertEquals(TIPO_EXAMEN_INTRABUCAL, seccionDelEnvio(AccionOdontologia.EXAMEN_INTRABUCAL))
        listOf(AccionOdontologia.CUOTA_ALTA, AccionOdontologia.CUOTAS_GENERAR, AccionOdontologia.CUOTA_EDITAR, AccionOdontologia.CUOTA_BAJA)
            .forEach { assertEquals(TIPO_CUOTA, seccionDelEnvio(it)) }
    }

    @Test
    fun las_secciones_de_una_fila_por_su_nombre() {
        assertEquals("Historia médica", descripcionDelEnvio(envio("k", AccionOdontologia.HISTORIA_MEDICA, "odw-odo_historia_medica-9", 1), null))
        assertEquals("Examen clínico", descripcionDelEnvio(envio("k", AccionOdontologia.EXAMEN_CLINICO, "odw-odo_examen_clinico-9", 1), null))
        assertEquals("Examen intrabucal", descripcionDelEnvio(envio("k", AccionOdontologia.EXAMEN_INTRABUCAL, "odp-odo_examen_intrabucal-p1", 1), null))
    }

    @Test
    fun cuota_por_su_fecha_su_texto_y_su_valor() {
        val e = envio("k", AccionOdontologia.CUOTA_EDITAR, "odw-q5", 1, datos = mapOf("valor" to "999.00"))
        assertEquals(
            "05/03/2026 · Cuota 2 · Valor 1500,50",
            descripcionDelEnvio(e, DatoDelEnvio.Cuota(LocalDate(2026, 3, 5), "Cuota 2", valor = 150050)),
            "manda la fila del dispositivo",
        )
        // Sin fecha ni valor en la fila (dato viejo de la web): lo que haya.
        assertEquals("Cuota 2", descripcionDelEnvio(e.copy(datos = emptyMap()), DatoDelEnvio.Cuota(null, "Cuota 2", valor = null)))
    }

    @Test
    fun cuota_que_ya_no_esta_en_el_dispositivo_con_los_datos_del_envio() {
        val alta = envio(
            "k", AccionOdontologia.CUOTA_ALTA, "odp-q1", 1,
            datos = mapOf("cuota" to "Cuota adicional", "valor" to "-250.50", "descripcion" to "", "extra" to "", "fecha" to "2026-11-30", "pagado" to "0"),
        )
        assertEquals("30/11/2026 · Cuota adicional · Valor -250,50", descripcionDelEnvio(alta, null))
        // El cambio lleva solo sus campos (RF-25).
        assertEquals("Valor 200,00", descripcionDelEnvio(envio("k", AccionOdontologia.CUOTA_EDITAR, "odw-q5", 1, datos = mapOf("valor" to "200.00")), null))
        // La baja no lleva nada: el nombre de la sección.
        assertEquals("Plan de pagos", descripcionDelEnvio(envio("k", AccionOdontologia.CUOTA_BAJA, "odw-q5", 1), null))
    }

    @Test
    fun generar_por_la_cantidad_de_cuotas_y_sus_fechas() {
        val tres = datosDeGenerar(
            listOf(
                cuotaDelGenerar("odp-qa", "Cuota inicial 1", "2026-03-05"),
                cuotaDelGenerar("odp-qb", "Cuota 1", "2026-04-05"),
                cuotaDelGenerar("odp-qc", "Cuota 2", "2026-05-05"),
            ),
        )
        assertEquals("3 cuotas · del 05/03/2026 al 05/05/2026", descripcionDelEnvio(envio("k", AccionOdontologia.CUOTAS_GENERAR, "odp-g1", 1, datos = tres), null))
        val una = datosDeGenerar(listOf(cuotaDelGenerar("odp-qa", "Cuota 1", "2026-03-05")))
        assertEquals("1 cuota · 05/03/2026", descripcionDelEnvio(envio("k", AccionOdontologia.CUOTAS_GENERAR, "odp-g1", 1, datos = una), null))
        val mismaFecha = datosDeGenerar(listOf(cuotaDelGenerar("odp-qa", "Cuota inicial 1", "2026-03-05"), cuotaDelGenerar("odp-qb", "Cuota inicial 2", "2026-03-05")))
        assertEquals("2 cuotas · 05/03/2026", descripcionDelEnvio(envio("k", AccionOdontologia.CUOTAS_GENERAR, "odp-g1", 1, datos = mismaFecha), null))
        // Datos que no se entienden: el nombre de la sección.
        assertEquals("Plan de pagos", descripcionDelEnvio(envio("k", AccionOdontologia.CUOTAS_GENERAR, "odp-g1", 1, datos = mapOf(DATO_CUOTAS to "{")), null))
    }

    @Test
    fun los_envios_de_ortodoncia_en_la_lista_con_su_seccion_y_su_dato() {
        // RF-32: la sección salió del perfil (o el médico la ocultó): se resuelven desde el contador con la descripción de RF-33.
        val envios = listOf(
            envio("k1", AccionOdontologia.HISTORIA_MEDICA, "odw-odo_historia_medica-9", 1, rechazado),
            envio("k2", AccionOdontologia.CUOTA_EDITAR, "odw-q5", 2, conflicto, datos = mapOf("valor" to "200.00")),
        )
        val datos = mapOf("odw-q5" to DatoDelEnvio.Cuota(LocalDate(2026, 3, 5), "Cuota 2", valor = 20000))
        val lista = listaDelContador(envios, alertaYOdontograma, emptySet(), catalogo, datoDe = { datos[it.datoId] })
        assertEquals(listOf("Historia médica", "Plan de pagos"), lista.map { it.seccion })
        assertEquals(listOf("Historia médica", "05/03/2026 · Cuota 2 · Valor 200,00"), lista.map { it.dato })
        assertEquals(listOf(AccionDeEnvio.VER_LO_DE_LA_WEB, AccionDeEnvio.ENVIAR_IGUAL), lista[1].acciones)
        // Oculta por el médico, igual.
        val conLaHistoria = conPerfil(perfil(TIPO_HISTORIA_MEDICA to "Historia"))
        assertEquals(listOf("odw-odo_historia_medica-9"), listaDelContador(envios.take(1), conLaHistoria, setOf(TIPO_HISTORIA_MEDICA), catalogo, datoDe = sinDatos).map { it.datoId })
        assertEquals(emptyList(), listaDelContador(envios.take(1), conLaHistoria, emptySet(), catalogo, datoDe = sinDatos))
    }

    @Test
    fun un_generar_rechazado_es_un_elemento_y_sus_acciones_van_a_ese_envio() {
        val cuotas = listOf(cuotaDelGenerar("odp-qa", "Cuota 1", "2026-03-05"), cuotaDelGenerar("odp-qb", "Cuota 2", "2026-04-05"))
        val generar = envio("odo:g1", AccionOdontologia.CUOTAS_GENERAR, "odp-g1", 1, rechazado, datos = datosDeGenerar(cuotas))
        val otro = envio("odo:a1", AccionOdontologia.ALERTA, "odw-alerta", 2)
        val envios = listOf(generar, otro)
        val item = listaDelContador(envios, sinPerfil, emptySet(), catalogo, datoDe = sinDatos).single()
        assertEquals("odp-g1", item.datoId)
        assertEquals("Plan de pagos", item.seccion)
        assertEquals("2 cuotas · del 05/03/2026 al 05/04/2026", item.dato)
        assertEquals(listOf(AccionDeEnvio.REINTENTAR, AccionDeEnvio.DESCARTAR), item.acciones)
        // Reintentar y Descartar desde la lista van al «Generar» entero (un solo envío con todas sus cuotas), como desde cada cuota.
        assertEquals(listOf("odo:g1"), clavesDeLaAccion(item.datoId, envios, AccionDeEnvio.REINTENTAR))
        assertEquals(listOf("odo:g1"), clavesDeLaAccion(item.datoId, envios, AccionDeEnvio.DESCARTAR))
        assertEquals(clavesDeLaAccion("odp-qb", envios, AccionDeEnvio.DESCARTAR), clavesDeLaAccion(item.datoId, envios, AccionDeEnvio.DESCARTAR))
    }
}
