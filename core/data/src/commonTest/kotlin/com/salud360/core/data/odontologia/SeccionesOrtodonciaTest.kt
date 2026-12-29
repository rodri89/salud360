package com.salud360.core.data.odontologia

import com.salud360.core.data.hcgeneral.YA_NO_FIGURA_EN_LA_WEB
import com.salud360.core.data.repos.OdontologiaBackend
import com.salud360.core.model.hc.RegistroClinico
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Lo que muestran las secciones nuevas de ortodoncia (spec 105, T5; RF-32, RF-32b, RF-33 a RF-36b, RF-38b): `si`/`no`
 * exactos, grupos de casillas con los textos y el orden de la web, el plan de pagos ordenado y con dos decimales, y qué
 * muestra cada tarjeta. Datos inventados.
 */
class SeccionesOrtodonciaTest {

    private fun fila(id: String, tipo: String, campos: Map<String, String> = emptyMap(), fecha: LocalDate? = null) =
        RegistroClinico(id, "p1", null, "odontologia", tipo, fecha, campos + (OdontologiaBackend.CAMPO_FICHA to "1"))

    private fun cuota(remotoId: Long, fecha: LocalDate?, valor: String = "100", pagado: Boolean = false): RegistroClinico {
        val leida = cuotaDeLaWeb(remotoId, "Cuota $remotoId", valor, "desc $remotoId", "extra $remotoId", fecha?.toString(), pagado)!!
        return fila(leida.id, TIPO_CUOTA, leida.campos, leida.fecha)
    }

    // ---------- RF-32b: tratamiento médico, solo `si`/`no` exactos ----------

    @Test
    fun tratamiento_medico_marca_solo_si_y_no_exactos() {
        assertEquals(RespuestaTratamiento.SI, respuestaTratamiento("si"))
        assertEquals(RespuestaTratamiento.NO, respuestaTratamiento("no"))
        for (otro in listOf(null, "", "Si", "SI", "sí", " si", "si ", " no ", "No", "NO", "1", "0", "talvez")) {
            assertEquals(RespuestaTratamiento.NINGUNA, respuestaTratamiento(otro), "«$otro» no marca ninguna")
        }
    }

    // ---------- RF-32: historia médica ----------

    @Test
    fun la_historia_medica_muestra_las_ocho_afecciones_en_orden_con_su_casilla() {
        val campos = CASILLAS_HISTORIA_MEDICA.associateWith { "0" } + mapOf(
            "check1" to "1", "check8" to "1", CAMPO_TRATAMIENTO_MEDICO to "si", CAMPO_MEDICACION to "Uno\nDos",
        )
        val h = historiaMedicaParaMostrar(campos)
        assertEquals(
            listOf(
                "Enfermedades sanguíneas", "Problemas endócrinos", "Accidentes faciales", "Trastornos óseos", "Herpes",
                "Hepatitis", "Fiebre reumática", "Traumatismos dentarios",
            ),
            h.afecciones.map { it.texto },
        )
        assertEquals(listOf(true, false, false, false, false, false, false, true), h.afecciones.map { it.marcada })
        assertEquals(RespuestaTratamiento.SI, h.tratamiento)
        assertEquals("Uno\nDos", h.medicacion)
    }

    @Test
    fun una_casilla_que_no_vino_se_ve_sin_marcar_y_el_tratamiento_raro_no_marca_nada() {
        val h = historiaMedicaParaMostrar(mapOf("check2" to "1", CAMPO_TRATAMIENTO_MEDICO to "Si"))
        assertEquals(8, h.afecciones.size)
        assertEquals(listOf(false, true, false, false, false, false, false, false), h.afecciones.map { it.marcada })
        assertEquals(RespuestaTratamiento.NINGUNA, h.tratamiento)
        assertEquals("", h.medicacion)
    }

    @Test
    fun los_textos_de_la_historia_medica_son_los_de_la_web() {
        assertEquals("El paciente ha sufrido alguna vez:", TextosOrtodoncia.HA_SUFRIDO)
        assertEquals("El paciente ha estado en tratamiento médico durante los 2 últimos años:", TextosOrtodoncia.TRATAMIENTO_MEDICO)
        assertEquals("Medicación actual", TextosOrtodoncia.MEDICACION_ACTUAL)
        assertEquals("SI", TextosOrtodoncia.SI); assertEquals("NO", TextosOrtodoncia.NO)
    }

    // ---------- RF-33: grupos de casillas ----------

    @Test
    fun el_examen_clinico_tiene_sus_nueve_grupos_con_los_textos_y_el_orden_de_la_web() {
        assertEquals("Examen extrabucal", TextosOrtodoncia.EXAMEN_EXTRABUCAL)
        assertEquals(
            listOf(
                "Estructura facial" to listOf("Simétrica", "Asimétrica"),
                "Tercio inferior" to listOf("Normal", "Aumentado", "Disminuido"),
                "Competencia labial" to listOf("Normal", "No cierra", "Con tensión"),
                "Línea media facial" to listOf("Coincide", "No coincide"),
                "Sonrisa gingival" to listOf("No", "Sí"),
                "Perfil" to listOf("Cóncavo", "Convexo", "Recto"),
                "Surco mentolabial" to listOf("Normal", "Pronunciado", "No existe"),
                "Surco nasolabial" to listOf("Normal", "Pronunciado", "No existe"),
                "Nariz" to listOf("Normal", "Grande", "Pequeña"),
            ),
            GRUPOS_EXAMEN_CLINICO.map { it.titulo to it.opciones.map(OpcionDeCasilla::texto) },
        )
        assertEquals(CASILLAS_EXAMEN_CLINICO, GRUPOS_EXAMEN_CLINICO.flatMap { g -> g.opciones.map { it.campo } })
        assertEquals(List(9) { null }, GRUPOS_EXAMEN_CLINICO.map { it.subtitulo })
    }

    @Test
    fun el_examen_intrabucal_tiene_sus_grupos_con_los_laterales_por_canina_y_molar() {
        val case = listOf("Case I", "Case II", "Case III")
        assertEquals(
            listOf(
                Triple("Encías", null, listOf("Normal", "Hipertrófica", "Edematosa")),
                Triple("Higiene oral", null, listOf("Buena", "Regular", "Deficiente")),
                Triple("Líneas medias dentarias", null, listOf("Coinciden", "No coinciden")),
                Triple("Overjet", null, listOf("Normal", "Aumentado", "Disminuido")),
                Triple("Overbite", null, listOf("Normal", "Aumentado", "Disminuido")),
                Triple("Lateral derecho", "Canina", case),
                Triple("Lateral derecho", "Molar", case),
                Triple("Lateral izquierdo", "Canina", case),
                Triple("Lateral izquierdo", "Molar", case),
                Triple("Mordida", null, listOf("Abierta", "Cruzada ant.", "Cruzada post.")),
            ),
            GRUPOS_EXAMEN_INTRABUCAL.map { Triple(it.titulo, it.subtitulo, it.opciones.map(OpcionDeCasilla::texto)) },
        )
        assertEquals(CASILLAS_EXAMEN_INTRABUCAL, GRUPOS_EXAMEN_INTRABUCAL.flatMap { g -> g.opciones.map { it.campo } })
    }

    @Test
    fun cada_casilla_se_muestra_como_vino_incluso_contradictorias_o_todas_sin_marcar() {
        val contradictorias = examenParaMostrar(mapOf("estructura_simetrica" to "1", "estructura_asimetrica" to "1"), GRUPOS_EXAMEN_CLINICO)
        assertEquals(listOf(true, true), contradictorias.first().casillas.map { it.marcada })
        assertEquals(listOf("Simétrica", "Asimétrica"), contradictorias.first().casillas.map { it.texto })
        assertEquals("Estructura facial", contradictorias.first().titulo)

        val sinMarcar = examenParaMostrar(CASILLAS_EXAMEN_INTRABUCAL.associateWith { "0" }, GRUPOS_EXAMEN_INTRABUCAL)
        assertEquals(10, sinMarcar.size)
        assertEquals(29, sinMarcar.sumOf { it.casillas.size })
        assertEquals(false, sinMarcar.any { g -> g.casillas.any { it.marcada } })
        assertEquals("Canina", sinMarcar[5].subtitulo)
    }

    // ---------- RF-34, RF-35: plan de pagos ----------

    @Test
    fun las_cuotas_van_por_fecha_de_la_mas_vieja_y_a_igual_fecha_por_id_de_la_web() {
        val d1 = LocalDate(2026, 1, 10); val d2 = LocalDate(2026, 2, 10)
        val desordenadas = listOf(cuota(9, d2), cuota(12, d1), cuota(3, d2), cuota(20, d1), cuota(100, d1))
        assertEquals(listOf("odw-q12", "odw-q20", "odw-q100", "odw-q3", "odw-q9"), cuotasOrdenadas(desordenadas).map { it.id })
    }

    @Test
    fun las_cuotas_sin_fecha_van_primero_como_las_manda_la_web() {
        val ordenadas = cuotasOrdenadas(listOf(cuota(5, LocalDate(2026, 1, 1)), cuota(8, null), cuota(2, null)))
        assertEquals(listOf("odw-q2", "odw-q8", "odw-q5"), ordenadas.map { it.id })
    }

    @Test
    fun el_valor_va_con_dos_decimales_coma_y_signo() {
        assertEquals("1500,00", valorDeCuota(cuota(1, null, "1500").campos))
        assertEquals("1500,50", valorDeCuota(cuota(1, null, "1500.5").campos))
        assertEquals("0,00", valorDeCuota(cuota(1, null, "0").campos))
        assertEquals("-250,05", valorDeCuota(cuota(1, null, "-250.05").campos))
        // Sin el valor en centavos (no debería pasar: la lectura no guarda la cuota), el de la web tal cual; si tampoco, vacío.
        assertEquals("12.5", valorDeCuota(mapOf(CAMPO_VALOR_WEB to "12.5")))
        assertEquals("", valorDeCuota(emptyMap()))
    }

    @Test
    fun la_tabla_del_plan_de_pagos_trae_cada_columna_con_su_marca_ya_no_figura() {
        val a = cuota(7, LocalDate(2026, 3, 5), "-10.5", pagado = true)
        val b = cuota(4, LocalDate(2026, 3, 1), "200")
        val tabla = planDePagosParaMostrar(listOf(a, b), AusenciasOdontologia(ids = setOf("odw-q7")))
        assertEquals(listOf("Cuota", "Valor", "Descripción", "Extra", "Fecha", "Pagado"), TextosOrtodoncia.COLUMNAS_PLAN_DE_PAGOS)
        assertEquals(
            listOf(
                CuotaParaMostrar("odw-q4", "Cuota 4", "200,00", "desc 4", "extra 4", "01/03/2026", pagado = false, yaNoFigura = false),
                CuotaParaMostrar("odw-q7", "Cuota 7", "-10,50", "desc 7", "extra 7", "05/03/2026", pagado = true, yaNoFigura = true),
            ),
            tabla,
        )
        val sinFecha = planDePagosParaMostrar(listOf(fila("odw-q1", TIPO_CUOTA, mapOf(CAMPO_VALOR_CENTAVOS to "0"))), AusenciasOdontologia())
        assertEquals(CuotaParaMostrar("odw-q1", "", "0,00", "", "", "", pagado = false, yaNoFigura = false), sinFecha.single())
    }

    // ---------- RF-36, RF-36b, RF-38b: qué muestra cada tarjeta ----------

    @Test
    fun seccion_de_una_fila_con_datos_se_muestra_y_lleva_la_marca_si_ya_no_figura() {
        val h = fila(IdsOdontologiaWeb.historiaMedica(1), TIPO_HISTORIA_MEDICA, mapOf("check1" to "1"))
        assertEquals(EstadoDeTarjetaOrtodoncia.ConDatos(yaNoFigura = false), estadoDeLaTarjeta(h, llegoElBloque = true, AusenciasOdontologia()))
        // RF-38b: «sin cargar» después de tener datos → los últimos datos con la marca, nunca «Sin datos cargados en la web».
        val marcada = AusenciasOdontologia(ids = setOf(h.id))
        assertEquals(EstadoDeTarjetaOrtodoncia.ConDatos(yaNoFigura = true), estadoDeLaTarjeta(h, llegoElBloque = true, marcada))
        // RF-36b: sin bloque (servidor viejo) se ve lo último traído.
        assertEquals(EstadoDeTarjetaOrtodoncia.ConDatos(yaNoFigura = false), estadoDeLaTarjeta(h, llegoElBloque = false, AusenciasOdontologia()))
    }

    @Test
    fun fila_con_todas_las_casillas_sin_marcar_no_es_sin_datos() {
        val h = fila(IdsOdontologiaWeb.examenClinico(1), TIPO_EXAMEN_CLINICO, CASILLAS_EXAMEN_CLINICO.associateWith { "0" })
        assertEquals(EstadoDeTarjetaOrtodoncia.ConDatos(yaNoFigura = false), estadoDeLaTarjeta(h, llegoElBloque = true, AusenciasOdontologia()))
    }

    @Test
    fun sin_fila_el_aviso_depende_de_si_llego_el_bloque() {
        assertEquals(EstadoDeTarjetaOrtodoncia.SinDatosEnLaWeb, estadoDeLaTarjeta(null, llegoElBloque = true, AusenciasOdontologia()))
        assertEquals(EstadoDeTarjetaOrtodoncia.LaWebTodaviaNoLaEnvia, estadoDeLaTarjeta(null, llegoElBloque = false, AusenciasOdontologia()))
    }

    @Test
    fun el_plan_de_pagos_sin_cuotas_sigue_la_misma_regla_y_sus_marcas_van_por_cuota() {
        assertEquals(EstadoDeTarjetaOrtodoncia.SinDatosEnLaWeb, estadoDelPlanDePagos(emptyList(), llegoElBloque = true))
        assertEquals(EstadoDeTarjetaOrtodoncia.LaWebTodaviaNoLaEnvia, estadoDelPlanDePagos(emptyList(), llegoElBloque = false))
        // La marca «Ya no figura en la web» del plan va en cada cuota (RF-38), no en la tarjeta.
        assertEquals(EstadoDeTarjetaOrtodoncia.ConDatos(yaNoFigura = false), estadoDelPlanDePagos(listOf(cuota(1, null)), llegoElBloque = true))
        assertEquals(EstadoDeTarjetaOrtodoncia.ConDatos(yaNoFigura = false), estadoDelPlanDePagos(listOf(cuota(1, null)), llegoElBloque = false))
    }

    @Test
    fun los_avisos_de_cada_tarjeta_son_los_de_la_spec() {
        assertEquals("Sin datos cargados en la web", avisoDeLaTarjeta(EstadoDeTarjetaOrtodoncia.SinDatosEnLaWeb))
        assertEquals("La web de odontología todavía no envía esta sección", avisoDeLaTarjeta(EstadoDeTarjetaOrtodoncia.LaWebTodaviaNoLaEnvia))
        assertEquals(YA_NO_FIGURA_EN_LA_WEB, avisoDeLaTarjeta(EstadoDeTarjetaOrtodoncia.ConDatos(yaNoFigura = true)))
        assertNull(avisoDeLaTarjeta(EstadoDeTarjetaOrtodoncia.ConDatos(yaNoFigura = false)))
    }

    /** Una tarjeta solo con el aviso, sin casillas ni filas. */
    private fun sinDatos(aviso: String): TarjetaDeOrtodoncia<Nothing> = TarjetaDeOrtodoncia(aviso, null)

    // ---------- T8: lo que dibuja cada tarjeta con lo del paciente (RF-31 a RF-36b, RF-38, RF-38b) ----------

    @Test
    fun la_tarjeta_de_historia_medica_trae_los_datos_y_el_aviso_que_corresponde() {
        val h = fila(IdsOdontologiaWeb.historiaMedica(1), TIPO_HISTORIA_MEDICA, mapOf("check3" to "1", CAMPO_TRATAMIENTO_MEDICO to "no", CAMPO_MEDICACION to "Ninguna"))
        val t = tarjetaHistoriaMedica(OrtodonciaDelPaciente(historiaMedica = h, llegoElBloque = true))
        assertNull(t.aviso)
        assertEquals(historiaMedicaParaMostrar(h.campos), t.datos)
        assertEquals(RespuestaTratamiento.NO, t.datos!!.tratamiento)
        // RF-38b: los últimos datos con la marca en la tarjeta entera.
        val marcada = tarjetaHistoriaMedica(OrtodonciaDelPaciente(historiaMedica = h, llegoElBloque = true, ausencias = AusenciasOdontologia(ids = setOf(h.id))))
        assertEquals(YA_NO_FIGURA_EN_LA_WEB, marcada.aviso)
        assertEquals(t.datos, marcada.datos)
        // RF-36: sin fila y con el bloque, el aviso y ninguna casilla (ni un «NO» que la web no tiene).
        assertEquals<Any>(sinDatos(TextosOrtodoncia.SIN_DATOS_EN_LA_WEB), tarjetaHistoriaMedica(OrtodonciaDelPaciente(llegoElBloque = true)))
        // RF-36b: sin bloque (servidor viejo) y nada traído.
        assertEquals<Any>(sinDatos(TextosOrtodoncia.LA_WEB_TODAVIA_NO_LA_ENVIA), tarjetaHistoriaMedica(OrtodonciaDelPaciente()))
    }

    @Test
    fun las_tarjetas_de_los_examenes_usan_cada_una_su_fila_y_sus_grupos() {
        val clinico = fila(IdsOdontologiaWeb.examenClinico(1), TIPO_EXAMEN_CLINICO, mapOf("estructura_simetrica" to "1", "estructura_asimetrica" to "1"))
        val intrabucal = fila(IdsOdontologiaWeb.examenIntrabucal(1), TIPO_EXAMEN_INTRABUCAL, CASILLAS_EXAMEN_INTRABUCAL.associateWith { "0" })
        val o = OrtodonciaDelPaciente(examenClinico = clinico, examenIntrabucal = intrabucal, llegoElBloque = true)
        val c = tarjetaExamenClinico(o)
        assertNull(c.aviso)
        assertEquals(examenParaMostrar(clinico.campos, GRUPOS_EXAMEN_CLINICO), c.datos)
        // Contradictorias: las dos marcadas, sin corregir.
        assertEquals(listOf(true, true), c.datos!!.first().casillas.map { it.marcada })
        val i = tarjetaExamenIntrabucal(o)
        assertNull(i.aviso, "todas sin marcar no es «sin datos»")
        assertEquals(examenParaMostrar(intrabucal.campos, GRUPOS_EXAMEN_INTRABUCAL), i.datos)
        // Cada una con su propia fila: sin la del intrabucal, solo esa tarjeta dice «Sin datos cargados en la web».
        val soloClinico = o.copy(examenIntrabucal = null)
        assertEquals(c, tarjetaExamenClinico(soloClinico))
        assertEquals<Any>(sinDatos(TextosOrtodoncia.SIN_DATOS_EN_LA_WEB), tarjetaExamenIntrabucal(soloClinico))
        assertEquals<Any>(sinDatos(TextosOrtodoncia.LA_WEB_TODAVIA_NO_LA_ENVIA), tarjetaExamenClinico(OrtodonciaDelPaciente()))
    }

    @Test
    fun la_tarjeta_del_plan_de_pagos_trae_las_cuotas_ordenadas_con_su_marca() {
        val vieja = cuota(9, LocalDate(2026, 1, 10), valor = "-250.5")
        val nueva = cuota(3, LocalDate(2026, 2, 10), pagado = true)
        val ausencias = AusenciasOdontologia(ids = setOf(vieja.id))
        val t = tarjetaPlanDePagos(OrtodonciaDelPaciente(cuotas = listOf(nueva, vieja), llegoElBloque = true, ausencias = ausencias))
        assertNull(t.aviso, "la marca del plan va por cuota (RF-38)")
        assertEquals(planDePagosParaMostrar(listOf(vieja, nueva), ausencias), t.datos)
        assertEquals(listOf(true, false), t.datos!!.map { it.yaNoFigura })
        assertEquals<Any>(sinDatos(TextosOrtodoncia.SIN_DATOS_EN_LA_WEB), tarjetaPlanDePagos(OrtodonciaDelPaciente(llegoElBloque = true)))
        assertEquals<Any>(sinDatos(TextosOrtodoncia.LA_WEB_TODAVIA_NO_LA_ENVIA), tarjetaPlanDePagos(OrtodonciaDelPaciente()))
        // Sin bloque (servidor viejo), lo último traído.
        assertEquals(listOf(vieja.id), tarjetaPlanDePagos(OrtodonciaDelPaciente(cuotas = listOf(vieja))).datos!!.map { it.id })
    }
}
