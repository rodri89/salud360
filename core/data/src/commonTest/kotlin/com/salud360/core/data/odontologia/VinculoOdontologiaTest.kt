package com.salud360.core.data.odontologia

import com.salud360.core.data.network.hc.HcPacienteFicha
import com.salud360.core.model.pacientes.Paciente
import com.salud360.core.model.pacientes.Sexo
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Vínculo de un paciente con su ficha de odontología, solo por DNI, y emparejamiento de la cartera (spec 102, T10). */
class VinculoOdontologiaTest {

    private fun ficha(id: Long, dni: String = "30111222", sexo: String? = null) =
        HcPacienteFicha(id = id, nombre = "Ana", apellido = "Prueba", dni = dni, sexo = sexo)

    // ---------- Decidir el vínculo (RF-22 a RF-25) ----------

    @Test
    fun una_sola_ficha_con_ese_dni_vincula() {
        assertEquals(VinculoPorDni.Vinculado(7), decidirVinculoPorDni("30111222", listOf(ficha(7))))
    }

    @Test
    fun el_dni_se_compara_como_numero() {
        assertEquals(VinculoPorDni.Vinculado(7), decidirVinculoPorDni("30.111.222", listOf(ficha(7, dni = "30111222"))))
        assertEquals(VinculoPorDni.Vinculado(7), decidirVinculoPorDni("30 111 222", listOf(ficha(7, dni = "030111222"))))
    }

    @Test
    fun un_dni_invalido_no_vincula_y_dice_que_se_corrija() {
        for (dni in listOf("", "12A", "999", "99999", "99.999")) {
            val r = decidirVinculoPorDni(dni, listOf(ficha(7, dni = dni)))
            assertEquals(
                VinculoPorDni.SinVincular(MotivoSinVinculo.DOCUMENTO_INVALIDO, TextosVinculoOdontologia.documentoInvalido(dni)),
                r,
                dni,
            )
        }
        assertEquals(
            "El documento «12A» no sirve para la historia clínica de odontología: corregilo en la ficha del paciente",
            TextosVinculoOdontologia.documentoInvalido("12A"),
        )
    }

    @Test
    fun sin_ninguna_ficha_no_vincula() {
        val r = decidirVinculoPorDni("30.111.222", emptyList())
        assertEquals(
            VinculoPorDni.SinVincular(
                MotivoSinVinculo.SIN_FICHA,
                "No hay una ficha de odontología con el DNI 30111222 en tu cartera de la web",
            ),
            r,
        )
    }

    @Test
    fun las_fichas_con_otro_dni_no_cuentan() {
        val r = decidirVinculoPorDni("30111222", listOf(ficha(8, dni = "30111333")))
        assertEquals(MotivoSinVinculo.SIN_FICHA, (r as VinculoPorDni.SinVincular).motivo)
        assertEquals(VinculoPorDni.Vinculado(7), decidirVinculoPorDni("30111222", listOf(ficha(8, dni = "30111333"), ficha(7))))
    }

    @Test
    fun varias_fichas_con_el_mismo_dni_no_vinculan_ni_eligen() {
        val r = decidirVinculoPorDni("30111222", listOf(ficha(7), ficha(9, dni = "30.111.222")))
        assertEquals(
            VinculoPorDni.SinVincular(
                MotivoSinVinculo.VARIAS_FICHAS,
                "Hay más de una ficha de odontología con el DNI 30111222 en la web: avisale al administrador de la web",
            ),
            r,
        )
    }

    @Test
    fun la_misma_ficha_repetida_cuenta_una_vez() {
        assertEquals(VinculoPorDni.Vinculado(7), decidirVinculoPorDni("30111222", listOf(ficha(7), ficha(7))))
    }

    // ---------- Emparejar la cartera (RF-27) ----------

    private val indice = indicePorDni(
        listOf(
            "tobb-p1" to "30.111.222",
            "tobb-p2" to "30111333",
            "tobb-p3" to "30111333",
            "tobb-p4" to "sin dni",
            "hc-odontologia-p5" to "30111444",
            "hc-pediatria-p6" to "30111555",
        ),
        "odontologia",
    )

    @Test
    fun una_ficha_que_coincide_con_un_solo_paciente_de_la_app_es_ese_paciente() {
        assertEquals(EmparejamientoCartera.DeLaApp("tobb-p1"), emparejarFicha(ficha(10, dni = "30111222"), indice, "odontologia"))
        // Los de las otras HC son pacientes de la app como cualquiera.
        assertEquals(EmparejamientoCartera.DeLaApp("hc-pediatria-p6"), emparejarFicha(ficha(11, dni = "30111555"), indice, "odontologia"))
    }

    @Test
    fun una_ficha_sin_paciente_de_la_app_va_con_su_id_propio_siempre_el_mismo() {
        val e = emparejarFicha(ficha(12, dni = "30111999"), indice, "odontologia")
        assertEquals(EmparejamientoCartera.Propio("hc-odontologia-p12"), e)
        assertEquals(e, emparejarFicha(ficha(12, dni = "30111999"), indice, "odontologia"))
    }

    @Test
    fun una_ficha_que_coincide_con_varios_pacientes_va_con_su_id_propio() {
        assertEquals(EmparejamientoCartera.Propio("hc-odontologia-p13"), emparejarFicha(ficha(13, dni = "30111333"), indice, "odontologia"))
    }

    @Test
    fun una_ficha_con_dni_invalido_va_con_su_id_propio() {
        assertEquals(EmparejamientoCartera.Propio("hc-odontologia-p14"), emparejarFicha(ficha(14, dni = "12"), indice, "odontologia"))
    }

    @Test
    fun los_pacientes_propios_de_odontologia_no_cuentan_para_emparejar() {
        // El 5 es la copia propia de una ficha de odontología: no es «un paciente de la app» con ese DNI.
        assertEquals(EmparejamientoCartera.Propio("hc-odontologia-p15"), emparejarFicha(ficha(15, dni = "30111444"), indice, "odontologia"))
        assertFalse("hc-odontologia-p5" in indice.values.flatten())
    }

    @Test
    fun el_indice_usa_el_dni_como_numero_y_saltea_los_invalidos() {
        assertEquals(listOf("tobb-p1"), indice["30111222"])
        assertEquals(listOf("tobb-p2", "tobb-p3"), indice["30111333"])
        assertTrue(indice.values.flatten().none { it == "tobb-p4" })
    }

    // ---------- Con la unión de la spec 009 (102 RF-25 y RF-27 modificadas) ----------

    @Test
    fun los_satelites_no_cuentan_para_emparejar() {
        // Un satélite (ficha gemela) es la misma persona que su principal: la ficha va con el principal, no con una copia propia.
        val conSatelite = indicePorDni(listOf("tobb-p1" to "30111222", "uuid-s" to "30.111.222"), "odontologia", satelites = setOf("uuid-s"))
        assertEquals(listOf("tobb-p1"), conSatelite["30111222"])
        assertEquals(EmparejamientoCartera.DeLaApp("tobb-p1"), emparejarFicha(ficha(10), conSatelite, "odontologia"))
    }

    @Test
    fun una_ficha_cuyo_dni_se_repite_en_la_cartera_va_con_su_id_propio() {
        // Varias fichas con un DNI: cada una con su copia propia; el unificador decide si son gemelas o personas distintas.
        val repetidos = dnisRepetidos(listOf(ficha(10), ficha(11, dni = "030.111.222"), ficha(12, dni = "30111333")))
        assertEquals(setOf("30111222"), repetidos)
        assertEquals(EmparejamientoCartera.Propio("hc-odontologia-p10"), emparejarFicha(ficha(10), indice, "odontologia", repetidos))
        assertEquals(EmparejamientoCartera.DeLaApp("tobb-p1"), emparejarFicha(ficha(10), indice, "odontologia"))
    }

    @Test
    fun la_misma_ficha_dos_veces_o_un_dni_invalido_no_son_repetidos() {
        assertEquals(emptySet(), dnisRepetidos(listOf(ficha(10), ficha(10), ficha(11, dni = "1"), ficha(12, dni = "1"))))
    }

    // ---------- Completar la ficha (RF-29) ----------

    @Test
    fun solo_se_completan_los_vacios() {
        val app = Paciente(id = "tobb-p1", dni = "30111222", nombre = "Ana", apellido = "", telefono = "111", mail = "")
        val web = HcPacienteFicha(
            id = 10, nombre = "ANA MARIA", apellido = "PRUEBA", dni = "30111222", sexo = "f", fechaNacimiento = "1990-05-04",
            telefono = "222", mail = "ana@ejemplo.test", domicilio = "Calle 1", localidad = "Bahía", obraSocial = "OS",
            numeroAfiliado = "99", obraSocialPlan = "P1",
        )
        val c = completarConFicha(app, web)
        assertEquals("Ana", c.nombre)
        assertEquals("PRUEBA", c.apellido)
        assertEquals("111", c.telefono)
        assertEquals("ana@ejemplo.test", c.mail)
        assertEquals(Sexo.F, c.sexo)
        assertEquals(LocalDate(1990, 5, 4), c.fechaNacimiento)
        assertEquals("Calle 1", c.domicilio); assertEquals("Bahía", c.localidad)
        assertEquals("OS", c.obraSocial); assertEquals("99", c.numeroAfiliado); assertEquals("P1", c.obraSocialPlan)
        assertEquals("30111222", c.dni)
    }

    @Test
    fun nada_cargado_se_pisa_ni_con_vacios_ni_con_otros_valores() {
        val app = Paciente(
            id = "tobb-p1", dni = "30.111.222", nombre = "Ana", apellido = "Prueba", sexo = Sexo.M,
            fechaNacimiento = LocalDate(1980, 1, 1), telefono = "111", mail = "a@b.test", domicilio = "D", localidad = "L",
            obraSocial = "O", numeroAfiliado = "N", obraSocialPlan = "P",
        )
        val web = HcPacienteFicha(id = 10, nombre = "", apellido = "Otra", dni = "30111222", sexo = "F", fechaNacimiento = "1990-05-04", telefono = "")
        assertEquals(app, completarConFicha(app, web))
    }

    @Test
    fun un_sexo_o_una_fecha_que_no_se_entienden_no_completan() {
        val app = Paciente(id = "tobb-p1", dni = "30111222", nombre = "Ana", apellido = "Prueba")
        val c = completarConFicha(app, HcPacienteFicha(id = 10, dni = "30111222", sexo = "Z", fechaNacimiento = "0000-00-00"))
        assertNull(c.sexo)
        assertNull(c.fechaNacimiento)
    }

    // ---------- Descartar el vínculo (RF-29c) ----------

    private val cartera = mapOf(10L to ficha(10, dni = "30111222"), 11L to ficha(11, dni = "30111333"))

    @Test
    fun el_vinculo_sigue_si_la_ficha_vuelve_con_el_mismo_dni() {
        assertTrue(vinculoSigueValiendo(10, "30.111.222", cartera))
    }

    @Test
    fun el_vinculo_se_descarta_si_la_ficha_ya_no_viene() {
        assertFalse(vinculoSigueValiendo(12, "30111222", cartera))
    }

    @Test
    fun el_vinculo_se_descarta_si_la_ficha_viene_con_otro_dni() {
        assertFalse(vinculoSigueValiendo(11, "30111222", cartera))
    }

    @Test
    fun el_vinculo_se_descarta_si_el_paciente_de_la_app_ya_no_tiene_un_dni_valido() {
        assertFalse(vinculoSigueValiendo(10, "12A", cartera))
    }

    @Test
    fun no_corresponde_al_pedir_el_contenido_muestra_el_motivo_sin_descartar() {
        val r = alNoCorresponderElContenido()
        assertEquals(MotivoSinVinculo.YA_NO_VINCULADO, r.motivo)
        assertFalse(r.descartarVinculo)
        assertEquals(
            "Este paciente ya no está vinculado con una ficha de tu cartera de odontología de la web",
            r.mensaje,
        )
        assertEquals(TextosVinculoOdontologia.YA_NO_VINCULADO, r.mensaje)
    }
}
