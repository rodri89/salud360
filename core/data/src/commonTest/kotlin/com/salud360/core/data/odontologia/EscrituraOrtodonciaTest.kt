package com.salud360.core.data.odontologia

import com.salud360.core.model.hc.RegistroClinico
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * Reglas puras de la escritura de ortodoncia (spec 108, A1; RF-11, RF-17, RF-21, RF-21b, RF-22, RF-22b, RF-23, RF-25):
 * historia médica con SI/NO obligatorio (si no, borrador), exámenes enteros, formulario vacío, validación de cuota con los
 * textos de la API, valores viejos sin tocar, generar cuotas con «hoy» como parámetro y solo los campos cambiados.
 * Datos inventados.
 */
class EscrituraOrtodonciaTest {

    private val hoy = LocalDate(2026, 12, 12)

    private fun cuotaValida(
        cuota: String = "Cuota adicional", valor: String = "1500,50", descripcion: String = "", extra: String = "",
        fecha: LocalDate? = hoy, pagado: Boolean = false,
    ) = CuotaEnPantalla(cuota, valor, descripcion, extra, fecha, pagado)

    private fun datos(
        cuota: String = "Cuota mensual 1", valor: Long = 150_050, descripcion: String = "desc", extra: String = "ext",
        fecha: LocalDate? = LocalDate(2026, 1, 10), pagado: Boolean = false,
    ) = DatosDeCuota(cuota, valor, descripcion, extra, fecha, pagado)

    // ---------- Historia médica (RF-11, RF-10) ----------

    @Test
    fun la_historia_sin_si_ni_no_queda_como_borrador_con_el_aviso_de_la_web() {
        val form = FormularioDeUnaFila(marcadas = setOf("check2"), medicacion = "Ibuprofeno")
        assertEquals(HistoriaParaEnviar.Borrador("Falta elegir SI o NO en tratamiento médico"), historiaParaEnviar(form))
        assertEquals(TextosEscrituraOrtodoncia.FALTA_SI_NO, (historiaParaEnviar(form) as HistoriaParaEnviar.Borrador).aviso)
    }

    @Test
    fun la_historia_con_si_o_no_se_envia_entera_con_si_no_en_minuscula() {
        val conSi = historiaParaEnviar(FormularioDeUnaFila(setOf("check1", "check8"), RespuestaTratamiento.SI, "Uno\nDos"))
        val esperado = CASILLAS_HISTORIA_MEDICA.associateWith { "0" } + mapOf(
            "check1" to "1", "check8" to "1", CAMPO_TRATAMIENTO_MEDICO to "si", CAMPO_MEDICACION to "Uno\nDos",
        )
        assertEquals(HistoriaParaEnviar.Envio(esperado), conSi)
        val conNo = historiaParaEnviar(FormularioDeUnaFila(tratamiento = RespuestaTratamiento.NO)) as HistoriaParaEnviar.Envio
        assertEquals("no", conNo.datos[CAMPO_TRATAMIENTO_MEDICO])
        assertEquals("", conNo.datos[CAMPO_MEDICACION], "medicación vacía = vacía")
        assertEquals(CASILLAS_HISTORIA_MEDICA.associateWith { "0" }, conNo.datos - CAMPO_TRATAMIENTO_MEDICO - CAMPO_MEDICACION)
    }

    @Test
    fun la_historia_no_manda_casillas_que_no_son_suyas() {
        val envio = historiaParaEnviar(FormularioDeUnaFila(setOf("check3", "nariz_grande"), RespuestaTratamiento.SI)) as HistoriaParaEnviar.Envio
        assertEquals(CASILLAS_HISTORIA_MEDICA.toSet() + CAMPO_TRATAMIENTO_MEDICO + CAMPO_MEDICACION, envio.datos.keys)
    }

    @Test
    fun una_historia_de_la_web_con_otro_valor_se_abre_sin_opcion_elegida() {
        val campos = CASILLAS_HISTORIA_MEDICA.associateWith { "0" } + mapOf("check4" to "1", CAMPO_TRATAMIENTO_MEDICO to "Si", CAMPO_MEDICACION to "x")
        val form = formularioDeLaFila(SeccionDeUnaFila.HISTORIA_MEDICA, campos)
        assertEquals(FormularioDeUnaFila(setOf("check4"), RespuestaTratamiento.NINGUNA, "x"), form)
        assertEquals(HistoriaParaEnviar.Borrador(TextosEscrituraOrtodoncia.FALTA_SI_NO), historiaParaEnviar(form), "hay que elegir una")
        assertEquals(RespuestaTratamiento.SI, formularioDeLaFila(SeccionDeUnaFila.HISTORIA_MEDICA, mapOf(CAMPO_TRATAMIENTO_MEDICO to "si")).tratamiento)
    }

    // ---------- Exámenes (RF-12) y formulario vacío (RF-17) ----------

    @Test
    fun el_examen_se_envia_con_todas_sus_casillas_y_las_contradictorias_tal_cual() {
        val form = FormularioDeUnaFila(setOf("estructura_simetrica", "estructura_asimetrica", "check1"))
        val datos = examenParaEnviar(SeccionDeUnaFila.EXAMEN_CLINICO, form)
        assertEquals(CASILLAS_EXAMEN_CLINICO, datos.keys.toList(), "todas, en el orden de la web, sin las ajenas")
        assertEquals(setOf("estructura_simetrica", "estructura_asimetrica"), datos.filterValues { it == "1" }.keys)
        val intrabucal = examenParaEnviar(SeccionDeUnaFila.EXAMEN_INTRABUCAL, FormularioDeUnaFila(setOf("mordida_abierta")))
        assertEquals(CASILLAS_EXAMEN_INTRABUCAL, intrabucal.keys.toList())
        assertEquals(setOf("mordida_abierta"), intrabucal.filterValues { it == "1" }.keys)
    }

    @Test
    fun el_examen_se_abre_con_lo_que_vino_de_la_web() {
        val campos = CASILLAS_EXAMEN_INTRABUCAL.associateWith { "0" } + mapOf("encias_normal" to "1", "higiene_buena" to "1")
        assertEquals(FormularioDeUnaFila(setOf("encias_normal", "higiene_buena")), formularioDeLaFila(SeccionDeUnaFila.EXAMEN_INTRABUCAL, campos))
    }

    @Test
    fun el_formulario_vacio_deja_todo_en_no_y_la_historia_sigue_pidiendo_si_o_no() {
        for (s in SeccionDeUnaFila.entries) assertEquals(FormularioDeUnaFila(), formularioVacio(s))
        assertEquals(CASILLAS_EXAMEN_CLINICO.associateWith { "0" }, examenParaEnviar(SeccionDeUnaFila.EXAMEN_CLINICO, formularioVacio(SeccionDeUnaFila.EXAMEN_CLINICO)))
        assertEquals(CASILLAS_EXAMEN_INTRABUCAL.associateWith { "0" }, examenParaEnviar(SeccionDeUnaFila.EXAMEN_INTRABUCAL, formularioVacio(SeccionDeUnaFila.EXAMEN_INTRABUCAL)))
        assertEquals(HistoriaParaEnviar.Borrador(TextosEscrituraOrtodoncia.FALTA_SI_NO), historiaParaEnviar(formularioVacio(SeccionDeUnaFila.HISTORIA_MEDICA)))
    }

    // ---------- Hay algo que guardar (A10; RF-15, RF-17b) ----------

    @Test
    fun rf17b_el_formulario_vacio_sin_cambios_no_guarda_nada() {
        for (s in SeccionDeUnaFila.entries) assertEquals(GuardadoDeUnaFila.Nada, queGuardarDeUnaFila(s, formularioVacio(s), formularioVacio(s)))
    }

    @Test
    fun rf17b_un_cambio_en_el_examen_vacio_manda_la_seccion_entera_con_lo_no_marcado_en_no() {
        val s = SeccionDeUnaFila.EXAMEN_CLINICO
        val resultado = queGuardarDeUnaFila(s, formularioVacio(s), FormularioDeUnaFila(setOf("nariz_grande")))
        assertEquals(GuardadoDeUnaFila.Envio(CASILLAS_EXAMEN_CLINICO.associateWith { if (it == "nariz_grande") "1" else "0" }), resultado)
    }

    @Test
    fun rf17b_la_historia_vacia_con_si_manda_entera_y_sin_si_ni_no_queda_como_borrador() {
        val s = SeccionDeUnaFila.HISTORIA_MEDICA
        assertEquals(
            GuardadoDeUnaFila.Envio(CASILLAS_HISTORIA_MEDICA.associateWith { "0" } + mapOf(CAMPO_TRATAMIENTO_MEDICO to "si", CAMPO_MEDICACION to "")),
            queGuardarDeUnaFila(s, formularioVacio(s), FormularioDeUnaFila(tratamiento = RespuestaTratamiento.SI)),
        )
        assertEquals(
            GuardadoDeUnaFila.Borrador(TextosEscrituraOrtodoncia.FALTA_SI_NO),
            queGuardarDeUnaFila(s, formularioVacio(s), FormularioDeUnaFila(setOf("check3"))),
        )
    }

    @Test
    fun rf15_marcar_y_desmarcar_vuelve_a_lo_de_antes_y_no_guarda_nada() {
        val base = FormularioDeUnaFila(setOf("check1"), RespuestaTratamiento.SI, "Ibuprofeno")
        assertEquals(GuardadoDeUnaFila.Nada, queGuardarDeUnaFila(SeccionDeUnaFila.HISTORIA_MEDICA, base, base.copy()))
        val examen = FormularioDeUnaFila(setOf("encias_normal"))
        assertEquals(GuardadoDeUnaFila.Nada, queGuardarDeUnaFila(SeccionDeUnaFila.EXAMEN_INTRABUCAL, examen, FormularioDeUnaFila(setOf("encias_normal"))))
    }

    @Test
    fun cada_seccion_de_una_fila_tiene_su_tipo_de_fila_y_sus_casillas() {
        assertEquals(TIPO_HISTORIA_MEDICA, SeccionDeUnaFila.HISTORIA_MEDICA.tipo)
        assertEquals(TIPO_EXAMEN_CLINICO, SeccionDeUnaFila.EXAMEN_CLINICO.tipo)
        assertEquals(TIPO_EXAMEN_INTRABUCAL, SeccionDeUnaFila.EXAMEN_INTRABUCAL.tipo)
        assertEquals(CASILLAS_HISTORIA_MEDICA, SeccionDeUnaFila.HISTORIA_MEDICA.casillas)
    }

    // ---------- Cuota nueva y validación (RF-21) ----------

    @Test
    fun la_cuota_agregada_es_cuota_adicional_de_hoy_sin_pagar() {
        assertEquals(CuotaEnPantalla("Cuota adicional", "", "", "", hoy, false), cuotaAdicional(hoy))
    }

    @Test
    fun una_cuota_valida_no_tiene_aviso() {
        assertNull(validarCuota(cuotaValida()))
        assertNull(validarCuota(cuotaValida(valor = "0")))
        assertNull(validarCuota(cuotaValida(valor = "12345678.99")))
        assertNull(validarCuota(cuotaValida(valor = "10,")))
        assertNull(validarCuota(cuotaValida(valor = ",5")))
        assertNull(validarCuota(cuotaValida(cuota = "x".repeat(191))))
        assertNull(validarCuota(cuotaValida(cuota = "😀".repeat(191))), "191 caracteres aunque cada uno ocupe dos unidades")
        assertNull(validarCuota(cuotaValida(descripcion = "a".repeat(65_535), extra = "b".repeat(65_535))))
    }

    @Test
    fun el_valor_tiene_hasta_8_enteros_y_2_decimales_sin_negativos_y_es_obligatorio() {
        val aviso = "Valor: hasta 8 enteros y 2 decimales, sin negativos"
        assertEquals(aviso, TextosEscrituraOrtodoncia.VALOR_INVALIDO)
        for (v in listOf("10,555", "-5", "123456789", "", " ", ",", "1.0.0", "1a", "1,5,0")) {
            assertEquals(aviso, validarCuota(cuotaValida(valor = v)), "«$v»")
        }
    }

    @Test
    fun la_cuota_es_obligatoria_y_de_hasta_191_caracteres() {
        assertEquals("Cuota: no puede estar vacía", validarCuota(cuotaValida(cuota = "  ")))
        assertEquals("Cuota: hasta 191 caracteres", validarCuota(cuotaValida(cuota = "x".repeat(192))))
        assertEquals("Cuota: hasta 191 caracteres", validarCuota(cuotaValida(cuota = "😀".repeat(192))))
    }

    @Test
    fun descripcion_y_extra_hasta_65535_bytes() {
        assertEquals("Descripción: es demasiado larga", validarCuota(cuotaValida(descripcion = "a".repeat(65_536))))
        assertEquals("Descripción: es demasiado larga", validarCuota(cuotaValida(descripcion = "ñ".repeat(32_768))), "en bytes, no en letras")
        assertEquals("Extra: es demasiado largo", validarCuota(cuotaValida(extra = "a".repeat(65_536))))
    }

    @Test
    fun la_fecha_es_obligatoria() {
        assertEquals(TextosOdontologia.INGRESE_FECHA, validarCuota(cuotaValida(fecha = null)))
    }

    @Test
    fun los_avisos_salen_en_el_orden_de_los_campos() {
        assertEquals("Cuota: no puede estar vacía", validarCuota(cuotaValida(cuota = "", valor = "-1", fecha = null)))
        assertEquals(TextosEscrituraOrtodoncia.VALOR_INVALIDO, validarCuota(cuotaValida(valor = "-1", extra = "a".repeat(65_536), fecha = null)))
    }

    @Test
    fun la_cuota_nueva_viaja_con_punto_y_fecha_iso() {
        val c = cuotaValida(cuota = "Cuota adicional", valor = "1500,5", descripcion = "d", extra = "", pagado = true)
        assertEquals(
            mapOf("cuota" to "Cuota adicional", "valor" to "1500.50", "descripcion" to "d", "extra" to "", "fecha" to "2026-12-12", "pagado" to "1"),
            camposDeCuotaNueva(c),
        )
        assertFailsWith<IllegalArgumentException> { camposDeCuotaNueva(c.copy(valor = "-1")) }
    }

    // ---------- Edición: valores viejos sin tocar (RF-21b) y campos cambiados (RF-25) ----------

    @Test
    fun la_cuota_de_la_web_se_abre_con_dos_decimales_y_coma() {
        val fila = RegistroClinico(
            "odw-q7", "p1", null, "odontologia", TIPO_CUOTA, LocalDate(2026, 1, 10),
            cuotaDeLaWeb(7, "Cuota mensual 1", "-100.5", "desc", "ext", "2026-01-10", true)!!.campos,
        )
        val d = datosDeCuota(fila)!!
        assertEquals(DatosDeCuota("Cuota mensual 1", -10_050, "desc", "ext", LocalDate(2026, 1, 10), true), d)
        assertEquals(CuotaEnPantalla("Cuota mensual 1", "-100,50", "desc", "ext", LocalDate(2026, 1, 10), true), formularioDeCuota(d))
        assertNull(datosDeCuota(fila.copy(campos = fila.campos - CAMPO_VALOR_CENTAVOS)), "sin valor no se inventa uno")
    }

    @Test
    fun un_valor_negativo_que_no_se_toco_no_se_valida_ni_se_envia() {
        val original = datos(valor = -10_000)
        val editada = formularioDeCuota(original).copy(descripcion = "nueva")
        assertNull(validarCuota(editada, original))
        assertEquals(mapOf("descripcion" to "nueva"), camposCambiados(original, editada))
    }

    @Test
    fun un_valor_viejo_que_se_toco_se_valida_como_cualquiera() {
        val original = datos(valor = -10_000)
        assertEquals(TextosEscrituraOrtodoncia.VALOR_INVALIDO, validarCuota(formularioDeCuota(original).copy(valor = "10,555"), original))
        assertEquals(TextosEscrituraOrtodoncia.VALOR_INVALIDO, validarCuota(formularioDeCuota(original).copy(valor = ""), original))
        val a0 = formularioDeCuota(original).copy(valor = "0")
        assertNull(validarCuota(a0, original))
        assertEquals(mapOf("valor" to "0.00"), camposCambiados(original, a0), "de -100 a 0 es un cambio")
    }

    @Test
    fun al_editar_solo_se_validan_los_campos_cambiados() {
        val original = datos(cuota = "", fecha = null)
        val soloPagado = formularioDeCuota(original).copy(pagado = true)
        assertNull(validarCuota(soloPagado, original), "la cuota vacía y la fecha que faltan vienen de la web y no viajan")
        assertEquals(mapOf("pagado" to "1"), camposCambiados(original, soloPagado))
        assertEquals("Cuota: no puede estar vacía", validarCuota(formularioDeCuota(datos()).copy(cuota = " "), datos()))
        assertEquals(TextosOdontologia.INGRESE_FECHA, validarCuota(formularioDeCuota(datos()).copy(fecha = null), datos()))
    }

    @Test
    fun solo_viajan_los_campos_cambiados() {
        val original = datos()
        assertEquals(emptyMap(), camposCambiados(original, formularioDeCuota(original)), "abrir y cerrar no cambia nada")
        assertEquals(emptyMap(), camposCambiados(original, formularioDeCuota(original).copy(valor = "1500.5")), "el mismo monto escrito distinto")
        val todo = CuotaEnPantalla("Cuota final", "2000", "", "nuevo", LocalDate(2026, 2, 1), true)
        assertEquals(
            mapOf("cuota" to "Cuota final", "valor" to "2000.00", "descripcion" to "", "extra" to "nuevo", "fecha" to "2026-02-01", "pagado" to "1"),
            camposCambiados(original, todo),
        )
        assertEquals(mapOf("pagado" to "0"), camposCambiados(datos(pagado = true), formularioDeCuota(datos(pagado = true)).copy(pagado = false)))
        assertEquals(mapOf("fecha" to "2026-03-04"), camposCambiados(datos(fecha = null), formularioDeCuota(datos(fecha = null)).copy(fecha = LocalDate(2026, 3, 4))))
    }

    @Test
    fun una_cuota_pagada_se_edita_como_cualquiera() {
        val original = datos(pagado = true)
        val editada = formularioDeCuota(original).copy(cuota = "Cuota mensual 1 bis", valor = "10")
        assertNull(validarCuota(editada, original))
        assertEquals(mapOf("cuota" to "Cuota mensual 1 bis", "valor" to "10.00"), camposCambiados(original, editada))
    }

    // ---------- Generar cuotas (RF-22, RF-22b, RF-23) ----------

    @Test
    fun generar_crea_iniciales_y_mensuales_con_dos_decimales_sin_redondear_de_hoy_y_sin_pagar() {
        val cuotas = cuotasGeneradas("2", "10,55", "3", "1000", hoy)
        assertEquals(
            listOf("Cuota inicial 1", "Cuota inicial 2", "Cuota mensual 1", "Cuota mensual 2", "Cuota mensual 3"),
            cuotas.map { it.cuota },
        )
        assertEquals(listOf("10,55", "10,55", "1000,00", "1000,00", "1000,00"), cuotas.map { it.valor })
        assertEquals(setOf(hoy), cuotas.map { it.fecha }.toSet())
        assertEquals(setOf(false), cuotas.map { it.pagado }.toSet())
        assertEquals(setOf(""), cuotas.flatMap { listOf(it.descripcion, it.extra) }.toSet())
        assertEquals("10.55", camposDeCuotaNueva(cuotas.first())["valor"])
        assertEquals("2026-12-13", cuotasGeneradas("0", "", "1", "5", LocalDate(2026, 12, 13)).single().fecha.toString(), "«hoy» es el que recibe")
    }

    @Test
    fun generar_con_una_sola_clase_ignora_el_valor_de_la_otra() {
        assertNull(validarGenerar("0", "-5", "12", "1500"))
        assertEquals(12, cuotasGeneradas("0", "-5", "12", "1500", hoy).size)
        assertNull(validarGenerar("1", "100", "", ""), "cantidad vacía = 0")
        assertEquals(listOf("Cuota inicial 1"), cuotasGeneradas("1", "100", "", "", hoy).map { it.cuota })
    }

    @Test
    fun generar_valida_las_cantidades_de_0_a_120() {
        val aviso = "Cantidad: un número entero de 0 a 120"
        assertEquals(aviso, TextosEscrituraOrtodoncia.CANTIDAD_INVALIDA)
        for (n in listOf("121", "-1", "1,5", "1.0", "a", "1000000000000")) {
            assertEquals(aviso, validarGenerar(n, "100", "1", "100"), "iniciales «$n»")
            assertEquals(aviso, validarGenerar("1", "100", n, "100"), "mensuales «$n»")
        }
        assertNull(validarGenerar("120", "100", "120", "100"))
        assertEquals(240, cuotasGeneradas("120", "100", "120", "100", hoy).size)
        assertNull(validarGenerar(" 3 ", "100", "0", ""))
    }

    @Test
    fun generar_pide_al_menos_una_cuota() {
        assertEquals("Generá al menos una cuota", validarGenerar("0", "", "0", ""))
        assertEquals("Generá al menos una cuota", validarGenerar("", "100", "", "100"))
    }

    @Test
    fun generar_valida_el_valor_de_cada_clase_con_cantidad() {
        for (v in listOf("10,555", "-1", "", "123456789")) {
            assertEquals(TextosEscrituraOrtodoncia.VALOR_INVALIDO, validarGenerar("1", v, "0", ""), "inicial «$v»")
            assertEquals(TextosEscrituraOrtodoncia.VALOR_INVALIDO, validarGenerar("0", "", "1", v), "mensual «$v»")
        }
        assertEquals(TextosEscrituraOrtodoncia.CANTIDAD_INVALIDA, validarGenerar("121", "-1", "0", ""), "primero las cantidades")
    }

    @Test
    fun generar_con_algo_invalido_no_genera_ninguna() {
        assertFailsWith<IllegalArgumentException> { cuotasGeneradas("1", "10,555", "1", "100", hoy) }
        assertFailsWith<IllegalArgumentException> { cuotasGeneradas("0", "", "0", "", hoy) }
    }
}
