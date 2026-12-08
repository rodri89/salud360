package com.salud360.core.data.hcgeneral

import com.salud360.core.model.especialidad.CampoExamenFisico
import com.salud360.core.model.especialidad.CampoExamenFisico.CIRCUNFERENCIA_ABDOMINAL
import com.salud360.core.model.especialidad.CampoExamenFisico.FRECUENCIA_CARDIACA
import com.salud360.core.model.especialidad.CampoExamenFisico.IMC
import com.salud360.core.model.especialidad.CampoExamenFisico.NOTA
import com.salud360.core.model.especialidad.CampoExamenFisico.PERIMETRO_CEFALICO
import com.salud360.core.model.especialidad.CampoExamenFisico.PESO
import com.salud360.core.model.especialidad.CampoExamenFisico.TALLA
import com.salud360.core.model.especialidad.EspecialidadDefinition
import com.salud360.core.model.especialidad.SeccionDef
import com.salud360.core.model.especialidad.TipoConsultaDef
import com.salud360.core.model.especialidad.TipoSeccion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * El examen físico según el tipo de consulta (pediatría: la consulta «Enfermedad» es solo el texto, sin medidas, percentilos ni
 * curvas; «Control de salud» como siempre). Definiciones inventadas con la misma forma que pediatría, desarrollo infantil y la HC general.
 */
class ExamenFisicoDelTipoTest {
    private val render = "curvas_crecimiento"
    private val camposPediatria = setOf(PESO, TALLA, IMC, PERIMETRO_CEFALICO, CampoExamenFisico.IPD, CampoExamenFisico.TENSION_ARTERIAL, NOTA)

    private val control = TipoConsultaDef("control", "Control de salud", "control", listOf("examen_fisico", "curvas"))
    private val enfermedad = TipoConsultaDef(
        "enfermedad", "Enfermedad", "enfermedad", listOf("examen_fisico"),
        examenFisicoCampos = setOf(NOTA), conPercentilos = false,
    )
    private val pediatria = EspecialidadDefinition(
        "pediatria", "Pediatría", "hcpediatria", listOf(control, enfermedad),
        listOf(SeccionDef("curvas", "Curvas de crecimiento", TipoSeccion.CUSTOM, renderKey = render)),
        examenFisicoCampos = camposPediatria, conPercentilos = true,
    )

    /** Como desarrollo infantil: percentilos, sin sección de curvas. */
    private val desarrollo = EspecialidadDefinition(
        "desarrollo_infantil", "Desarrollo infantil", "di", listOf(TipoConsultaDef("consulta", "Consulta", "c", listOf("examen_fisico"))),
        emptyList(), examenFisicoCampos = setOf(PESO, TALLA, PERIMETRO_CEFALICO, NOTA), conPercentilos = true,
    )

    /** Como la HC general: FC y CA solo para leer. */
    private val general = EspecialidadDefinition(
        "clinica", "Clínica", "hclinica", listOf(TipoConsultaDef("consulta", "Consulta", "c", listOf("examen_fisico"))), emptyList(),
        examenFisicoCampos = setOf(PESO, NOTA), examenFisicoSoloLectura = setOf(FRECUENCIA_CARDIACA, CIRCUNFERENCIA_ABDOMINAL),
    )

    @Test
    fun enfermedad_de_pediatria_solo_tiene_la_nota_y_sin_percentilos_ni_enlace() {
        assertEquals(setOf(NOTA), camposExamenDelTipo(pediatria, enfermedad))
        assertFalse(percentilosDelTipo(pediatria, enfermedad))
        assertFalse(muestraEnlaceCurvas(pediatria, enfermedad, render))
        assertEquals(ModoCampoExamen.EDITABLE, modoCampoExamen(pediatria, NOTA, "", soloLectura = false, tipo = enfermedad))
    }

    @Test
    fun en_enfermedad_las_medidas_se_ocultan_aunque_tengan_valor_abierta_o_en_lectura() {
        listOf(PESO, TALLA, IMC, PERIMETRO_CEFALICO, CampoExamenFisico.IPD, CampoExamenFisico.TENSION_ARTERIAL).forEach { campo ->
            assertEquals(ModoCampoExamen.OCULTO, modoCampoExamen(pediatria, campo, "12", soloLectura = false, tipo = enfermedad), "$campo abierta")
            assertEquals(ModoCampoExamen.OCULTO, modoCampoExamen(pediatria, campo, "12", soloLectura = true, tipo = enfermedad), "$campo en lectura")
        }
        assertEquals(ModoCampoExamen.OCULTO, modoCampoExamen(pediatria, NOTA, "", soloLectura = true, tipo = enfermedad), "nota vacía en lectura")
        assertEquals(ModoCampoExamen.LECTURA, modoCampoExamen(pediatria, NOTA, "tos", soloLectura = true, tipo = enfermedad))
    }

    @Test
    fun control_de_salud_como_siempre() {
        assertEquals(camposPediatria, camposExamenDelTipo(pediatria, control))
        assertTrue(percentilosDelTipo(pediatria, control))
        assertTrue(muestraEnlaceCurvas(pediatria, control, render))
        assertEquals(ModoCampoExamen.EDITABLE, modoCampoExamen(pediatria, PESO, "", soloLectura = false, tipo = control))
        assertEquals(ModoCampoExamen.LECTURA, modoCampoExamen(pediatria, PESO, "12", soloLectura = true, tipo = control))
    }

    @Test
    fun tipo_desconocido_usa_lo_de_la_especialidad_pero_sin_enlace_si_la_especialidad_tiene_la_seccion_de_curvas() {
        assertEquals(camposPediatria, camposExamenDelTipo(pediatria, null))
        assertTrue(percentilosDelTipo(pediatria, null))
        assertFalse(muestraEnlaceCurvas(pediatria, null, render))
        assertEquals(ModoCampoExamen.EDITABLE, modoCampoExamen(pediatria, PESO, "", soloLectura = false, tipo = null))
    }

    @Test
    fun desarrollo_infantil_sin_seccion_de_curvas_sigue_con_el_enlace() {
        val tipo = desarrollo.tiposConsulta.single()
        assertTrue(muestraEnlaceCurvas(desarrollo, tipo, render))
        assertTrue(muestraEnlaceCurvas(desarrollo, null, render))
        assertTrue(percentilosDelTipo(desarrollo, tipo))
    }

    @Test
    fun sin_percentilos_no_hay_enlace() {
        assertFalse(muestraEnlaceCurvas(general, general.tiposConsulta.single(), render))
    }

    @Test
    fun hc_general_sin_cambios_fc_y_ca_con_valor_se_leen() {
        val tipo = general.tiposConsulta.single()
        assertEquals(setOf(PESO, NOTA), camposExamenDelTipo(general, tipo))
        assertEquals(ModoCampoExamen.LECTURA, modoCampoExamen(general, FRECUENCIA_CARDIACA, "80", soloLectura = false, tipo = tipo))
        assertEquals(ModoCampoExamen.LECTURA, modoCampoExamen(general, CIRCUNFERENCIA_ABDOMINAL, "94", soloLectura = true, tipo = tipo))
        assertEquals(ModoCampoExamen.OCULTO, modoCampoExamen(general, FRECUENCIA_CARDIACA, "", soloLectura = false, tipo = tipo))
        assertEquals(ModoCampoExamen.EDITABLE, modoCampoExamen(general, PESO, "", soloLectura = false, tipo = tipo))
    }
}
