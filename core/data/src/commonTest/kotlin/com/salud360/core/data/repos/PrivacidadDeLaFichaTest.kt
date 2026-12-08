package com.salud360.core.data.repos

import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.pacientes.Paciente
import com.salud360.core.model.pacientes.Sexo
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 009, RF-25 a RF-28 y RF-26b: qué ve de la ficha del paciente cada usuario según las historias clínicas que tiene
 * habilitadas. Todo puro. Datos inventados.
 */
class PrivacidadDeLaFichaTest {

    private val dia = LocalDate(2026, 1, 10)
    private fun consulta(id: String, esp: String, paciente: String = "tobb-p7") = Consulta(id, paciente, "tobb-m1", esp, "control", dia)

    private val consultas = listOf(
        consulta("c-ped", "pediatria"),
        consulta("c-cli", "clinica"),
        consulta("c-hep", "hepatologia"),
        consulta("c-odo", "odontologia"),
    )

    // ---- consultasVisibles ----

    @Test
    fun rf25_solo_las_consultas_de_las_hc_habilitadas() {
        assertEquals(listOf("c-ped"), consultasVisibles(consultas, listOf("pediatria")).map { it.id })
        assertEquals(listOf("c-ped", "c-odo"), consultasVisibles(consultas, listOf("odontologia", "pediatria")).map { it.id })
    }

    @Test
    fun rf25_hepatologia_es_la_hc_general() {
        assertEquals(listOf("c-cli", "c-hep"), consultasVisibles(consultas, listOf("clinica")).map { it.id })
        assertEquals(listOf("c-cli", "c-hep"), consultasVisibles(consultas, listOf("hepatologia")).map { it.id }, "un código viejo habilitado")
        assertEquals(listOf("c-cli", "c-hep"), consultasVisibles(consultas, listOf(" Clinica ")).map { it.id })
    }

    @Test
    fun rf28_sin_ninguna_hc_habilitada_no_se_ve_ninguna_consulta() {
        assertTrue(consultasVisibles(consultas, emptyList()).isEmpty())
    }

    @Test
    fun rf27_al_volver_a_habilitarla_se_vuelve_a_ver_porque_no_se_borra_nada() {
        assertTrue(consultasVisibles(consultas, listOf("clinica")).none { it.especialidad == "pediatria" })
        assertEquals(listOf("c-ped"), consultasVisibles(consultas, listOf("pediatria")).map { it.id })
    }

    @Test
    fun rf16_con_fichas_gemelas_solo_las_consultas_del_registro_de_la_ficha_elegida() {
        val todas = listOf(
            consulta("c-ped-principal", "pediatria", paciente = "tobb-p7"),
            consulta("c-ped-satelite", "pediatria", paciente = "hc-pediatria-p20"),
            consulta("c-cli", "clinica", paciente = "tobb-p7"),
        )

        val r = consultasVisibles(todas, listOf("pediatria", "clinica"), registroPorHc = mapOf("pediatria" to "hc-pediatria-p20"))

        assertEquals(listOf("c-ped-satelite", "c-cli"), r.map { it.id }, "las de la otra HC no cambian")
    }

    @Test
    fun rf16_con_fichas_gemelas_sin_elegir_no_se_ve_ninguna_consulta_de_esa_hc() {
        val todas = listOf(consulta("c-ped", "pediatria"), consulta("c-cli", "clinica"))

        val r = consultasVisibles(todas, listOf("pediatria", "clinica"), registroPorHc = mapOf("pediatria" to null))

        assertEquals(listOf("c-cli"), r.map { it.id })
    }

    @Test
    fun rf26_el_registro_elegido_de_una_hc_no_habilitada_no_abre_nada() {
        val r = consultasVisibles(consultas, listOf("clinica"), registroPorHc = mapOf("pediatria" to "tobb-p7"))

        assertTrue(r.none { it.especialidad == "pediatria" })
    }

    // ---- motivosVisibles ----

    @Test
    fun rf26_los_motivos_de_error_solo_de_las_hc_habilitadas() {
        val lecturas = listOf(
            LecturaDeLaFicha("pediatria", "Historia clínica de Pediatría: sin conexión."),
            LecturaDeLaFicha("clinica", "Historia clínica de Clínica: sesión vencida."),
            LecturaDeLaFicha("odontologia", null),
        )

        assertEquals(listOf("Historia clínica de Clínica: sesión vencida."), motivosVisibles(lecturas, listOf("clinica", "odontologia")))
        assertEquals(listOf("Historia clínica de Clínica: sesión vencida."), motivosVisibles(lecturas, listOf("hepatologia")))
        assertTrue(motivosVisibles(lecturas, emptyList()).isEmpty())
    }

    // ---- datosPersonalesVisibles (RF-26b, D8) ----

    private val paciente = Paciente(
        "tobb-p7", "99000101", "ANA", "PRUEBA", sexo = Sexo.F, fechaNacimiento = LocalDate(2015, 3, 1),
        telefono = "111", mail = "ana@ejemplo.test", domicilio = "CALLE PRUEBA 1", localidad = "CIUDAD", obraSocial = "OS PRUEBA",
        numeroAfiliado = "9", nombreMadre = "MADRE PRUEBA", telefonoMadre = "222", nombrePadre = "PADRE PRUEBA", telefonoPadre = "333",
        cantidadHermanos = 2, nota = "nota",
    )

    @Test
    fun rf26b_con_pediatria_se_ven_padre_madre_y_hermanos() {
        assertEquals(paciente, datosPersonalesVisibles(paciente, listOf("pediatria")))
        assertEquals(paciente, datosPersonalesVisibles(paciente, listOf("clinica", "pediatria")))
    }

    @Test
    fun rf26b_sin_pediatria_no_se_ven_padre_madre_sus_telefonos_ni_hermanos() {
        listOf(listOf("clinica"), listOf("hepatologia"), listOf("odontologia"), emptyList()).forEach { habilitadas ->
            val r = datosPersonalesVisibles(paciente, habilitadas)

            assertEquals("", r.nombreMadre, "$habilitadas")
            assertEquals("", r.telefonoMadre, "$habilitadas")
            assertEquals("", r.nombrePadre, "$habilitadas")
            assertEquals("", r.telefonoPadre, "$habilitadas")
            assertNull(r.cantidadHermanos, "$habilitadas")
        }
    }

    @Test
    fun rf26b_los_datos_comunes_se_ven_siempre() {
        val r = datosPersonalesVisibles(paciente, emptyList())

        assertEquals(paciente.copy(nombreMadre = "", telefonoMadre = "", nombrePadre = "", telefonoPadre = "", cantidadHermanos = null), r)
        assertEquals("111", r.telefono)
        assertEquals("ana@ejemplo.test", r.mail)
        assertEquals("CALLE PRUEBA 1", r.domicilio)
        assertEquals("OS PRUEBA", r.obraSocial)
        assertEquals(LocalDate(2015, 3, 1), r.fechaNacimiento)
        assertEquals(Sexo.F, r.sexo)
    }

    @Test
    fun rf26b_al_guardar_sin_pediatria_se_conservan_los_datos_que_no_se_mostraron() {
        val editado = datosPersonalesVisibles(paciente, listOf("clinica")).copy(telefono = "999")

        val r = conservarDatosOcultos(editado, original = paciente, habilitadas = listOf("clinica"))

        assertEquals(paciente.copy(telefono = "999"), r)
    }

    @Test
    fun rf26b_con_pediatria_lo_que_se_edita_es_lo_que_queda_aunque_se_borre() {
        val editado = paciente.copy(nombrePadre = "", cantidadHermanos = 3)

        assertEquals(editado, conservarDatosOcultos(editado, original = paciente, habilitadas = listOf("pediatria")))
    }

    @Test
    fun rf26b_la_pantalla_muestra_los_campos_de_padre_madre_y_hermanos_solo_con_pediatria() {
        assertTrue(muestraDatosDePediatria(listOf("pediatria")))
        assertTrue(muestraDatosDePediatria(listOf("clinica", " Pediatria ")))
        listOf(listOf("clinica"), listOf("hepatologia"), listOf("odontologia"), emptyList()).forEach { habilitadas ->
            assertEquals(false, muestraDatosDePediatria(habilitadas), "$habilitadas")
        }
    }
}
