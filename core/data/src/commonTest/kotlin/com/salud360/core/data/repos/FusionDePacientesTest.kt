package com.salud360.core.data.repos

import com.salud360.core.model.pacientes.MedicoPaciente
import com.salud360.core.model.pacientes.Paciente
import com.salud360.core.model.pacientes.Sexo
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Qué hacer con la ficha local cuando turnos contesta el alta de un paciente (`POST pacientes`), y cómo se fusionan
 * la ficha y los vínculos con médicos. Todo puro: ni red, ni base. Los datos son inventados.
 */
class FusionDePacientesTest {

    // ---- decidirTrasAlta ----

    @Test
    fun si_turnos_lo_creo_con_este_alta_se_conserva_la_ficha_local_y_se_anota_el_id() {
        val d = decidirTrasAlta(idLocal = "uuid-1", idRemoto = "tobb-p7", creado = true, remotaYaEnElDispositivo = false)

        assertEquals(DecisionDeAlta(AccionTrasAlta.ANOTAR_ID_REMOTO, yaExistia = false), d)
    }

    @Test
    fun si_el_dni_ya_existia_en_turnos_la_ficha_local_se_reemplaza_por_la_de_turnos() {
        val d = decidirTrasAlta(idLocal = "uuid-1", idRemoto = "tobb-p7", creado = false, remotaYaEnElDispositivo = false)

        assertEquals(DecisionDeAlta(AccionTrasAlta.REEMPLAZAR_LOCAL, yaExistia = true), d)
    }

    @Test
    fun si_la_ficha_de_turnos_ya_estaba_en_el_dispositivo_se_fusiona_aunque_turnos_diga_creado() {
        val d = decidirTrasAlta(idLocal = "uuid-1", idRemoto = "tobb-p7", creado = true, remotaYaEnElDispositivo = true)

        assertEquals(DecisionDeAlta(AccionTrasAlta.REEMPLAZAR_LOCAL, yaExistia = false), d, "turnos dice que lo creó: no se avisa que ya existía")
    }

    @Test
    fun si_la_ficha_local_ya_tiene_el_id_de_turnos_solo_se_actualiza() {
        val existia = decidirTrasAlta(idLocal = "tobb-p7", idRemoto = "tobb-p7", creado = false, remotaYaEnElDispositivo = true)
        val nuevo = decidirTrasAlta(idLocal = "tobb-p7", idRemoto = "tobb-p7", creado = true, remotaYaEnElDispositivo = true)

        assertEquals(DecisionDeAlta(AccionTrasAlta.ACTUALIZAR_LOCAL, yaExistia = true), existia)
        assertEquals(DecisionDeAlta(AccionTrasAlta.ACTUALIZAR_LOCAL, yaExistia = false), nuevo)
    }

    // ---- fusionarFicha ----

    @Test
    fun sin_ficha_previa_queda_la_de_turnos_tal_cual() {
        val nuevo = Paciente("tobb-p7", "30111222", "ANA", "PRUEBA", telefono = "000-1111")

        assertEquals(nuevo, fusionarFicha(null, nuevo))
    }

    @Test
    fun los_datos_de_turnos_mandan_sobre_los_locales() {
        val local = Paciente("uuid-1", "30111222", "ANA", "PRUEBA", telefono = "111", mail = "viejo@ejemplo.test", obraSocial = "OS LOCAL")
        val turnos = Paciente("tobb-p7", "30111222", "ANA MARIA", "PRUEBA", telefono = "222", mail = "nuevo@ejemplo.test", obraSocial = "OS TURNOS")

        val r = fusionarFicha(local, turnos)

        assertEquals("ANA MARIA", r.nombre)
        assertEquals("222", r.telefono)
        assertEquals("nuevo@ejemplo.test", r.mail)
        assertEquals("OS TURNOS", r.obraSocial)
    }

    @Test
    fun un_dato_que_turnos_trae_vacio_no_pisa_el_local() {
        val local = Paciente(
            "uuid-1", "30111222", "ANA", "PRUEBA", telefono = "111", mail = "ana@ejemplo.test", domicilio = "Calle 1", localidad = "Ciudad",
            fechaNacimiento = LocalDate(2020, 5, 17), obraSocial = "OS", numeroAfiliado = "9", obraSocialPlan = "PLAN", nota = "nota local",
        )
        val turnos = Paciente("tobb-p7", "30111222", "ANA", "PRUEBA")

        val r = fusionarFicha(local, turnos)

        assertEquals("111", r.telefono)
        assertEquals("ana@ejemplo.test", r.mail)
        assertEquals("Calle 1", r.domicilio)
        assertEquals("Ciudad", r.localidad)
        assertEquals(LocalDate(2020, 5, 17), r.fechaNacimiento)
        assertEquals("OS", r.obraSocial)
        assertEquals("9", r.numeroAfiliado)
        assertEquals("PLAN", r.obraSocialPlan)
        assertEquals("nota local", r.nota)
    }

    @Test
    fun la_ficha_fusionada_toma_el_id_de_turnos_y_conserva_los_datos_que_turnos_no_conoce() {
        val local = Paciente("uuid-1", "30111222", "ANA", "PRUEBA", nombreMadre = "MADRE DE PRUEBA", nacionalidad = "ARGENTINA")
        val turnos = Paciente("tobb-p7", "30111222", "ANA", "PRUEBA", telefono = "222")

        val r = fusionarFicha(local, turnos)

        assertEquals("tobb-p7", r.id)
        assertEquals("MADRE DE PRUEBA", r.nombreMadre)
        assertEquals("ARGENTINA", r.nacionalidad)
        assertEquals("222", r.telefono)
    }

    // ---- fusionarVinculos ----

    @Test
    fun los_vinculos_de_la_ficha_local_pasan_al_id_de_turnos() {
        val r = fusionarVinculos(
            locales = listOf(MedicoPaciente("tobb-m1", "uuid-1"), MedicoPaciente("tobb-m2", "uuid-1", bloqueado = true)),
            remotos = emptyList(),
            idRemoto = "tobb-p7",
        )

        assertEquals(
            listOf(MedicoPaciente("tobb-m1", "tobb-p7"), MedicoPaciente("tobb-m2", "tobb-p7", bloqueado = true)),
            r.sortedBy { it.medicoId },
        )
    }

    @Test
    fun si_el_medico_ya_tenia_el_vinculo_con_turnos_queda_uno_solo_y_activo() {
        val r = fusionarVinculos(
            locales = listOf(MedicoPaciente("tobb-m1", "uuid-1", activo = true)),
            remotos = listOf(MedicoPaciente("tobb-m1", "tobb-p7", activo = false, bloqueado = true)),
            idRemoto = "tobb-p7",
        )

        assertEquals(listOf(MedicoPaciente("tobb-m1", "tobb-p7", activo = true, bloqueado = true)), r, "el médico acaba de darlo de alta: vuelve a estar activo; el bloqueo es el que ya tenía turnos")
    }

    @Test
    fun los_vinculos_de_otros_medicos_que_ya_estaban_con_turnos_se_conservan() {
        val r = fusionarVinculos(
            locales = listOf(MedicoPaciente("tobb-m1", "uuid-1")),
            remotos = listOf(MedicoPaciente("tobb-m2", "tobb-p7")),
            idRemoto = "tobb-p7",
        )

        assertEquals(setOf("tobb-m1", "tobb-m2"), r.map { it.medicoId }.toSet())
        assertTrue(r.all { it.pacienteId == "tobb-p7" })
    }

    @Test
    fun un_vinculo_inactivo_local_no_reactiva_el_remoto() {
        val r = fusionarVinculos(
            locales = listOf(MedicoPaciente("tobb-m1", "uuid-1", activo = false)),
            remotos = listOf(MedicoPaciente("tobb-m1", "tobb-p7", activo = true)),
            idRemoto = "tobb-p7",
        )

        assertEquals(listOf(MedicoPaciente("tobb-m1", "tobb-p7", activo = true)), r)
    }

    @Test
    fun d9_si_el_paciente_estaba_bloqueado_en_alguno_de_los_vinculos_queda_bloqueado() {
        val desdeLocal = fusionarVinculos(
            locales = listOf(MedicoPaciente("tobb-m1", "uuid-1", bloqueado = true)),
            remotos = listOf(MedicoPaciente("tobb-m1", "tobb-p7", bloqueado = false)),
            idRemoto = "tobb-p7",
        )
        val desdeRemoto = fusionarVinculos(
            locales = listOf(MedicoPaciente("tobb-m1", "uuid-1", bloqueado = false)),
            remotos = listOf(MedicoPaciente("tobb-m1", "tobb-p7", bloqueado = true)),
            idRemoto = "tobb-p7",
        )

        assertEquals(listOf(MedicoPaciente("tobb-m1", "tobb-p7", bloqueado = true)), desdeLocal, "D9: el bloqueo se respeta")
        assertEquals(listOf(MedicoPaciente("tobb-m1", "tobb-p7", bloqueado = true)), desdeRemoto)
    }

    @Test
    fun rf24_inactivo_en_un_registro_y_activo_en_otro_queda_activo() {
        val r = fusionarVinculos(
            locales = listOf(MedicoPaciente("tobb-m1", "uuid-1", activo = true)),
            remotos = listOf(MedicoPaciente("tobb-m1", "tobb-p7", activo = false)),
            idRemoto = "tobb-p7",
        )

        assertEquals(listOf(MedicoPaciente("tobb-m1", "tobb-p7", activo = true)), r)
    }

    @Test
    fun d9_el_bloqueo_de_un_medico_no_cambia_a_los_demas() {
        val r = fusionarVinculos(
            locales = listOf(MedicoPaciente("tobb-m1", "uuid-1", bloqueado = true)),
            remotos = listOf(MedicoPaciente("tobb-m2", "tobb-p7")),
            idRemoto = "tobb-p7",
        )

        assertEquals(
            listOf(MedicoPaciente("tobb-m1", "tobb-p7", bloqueado = true), MedicoPaciente("tobb-m2", "tobb-p7")),
            r.sortedBy { it.medicoId },
        )
    }

    // ---- unirFichas (spec 009, RF-8 y RF-8b) ----

    @Test
    fun rf8_el_que_queda_conserva_sus_datos_y_los_absorbidos_solo_completan_los_vacios() {
        val queda = Paciente("tobb-p7", "99000101", "ANA", "PRUEBA", telefono = "111", obraSocial = "OS QUEDA")
        val absorbido = Paciente(
            "hc-pediatria-p10", "99.000.101", "ANITA", "PRUEBA", sexo = Sexo.F,
            fechaNacimiento = LocalDate(2015, 3, 1), telefono = "222", mail = "ana@ejemplo.test", obraSocial = "OS OTRA",
            nombreMadre = "MADRE PRUEBA", telefonoMadre = "333", nombrePadre = "PADRE PRUEBA", telefonoPadre = "444", cantidadHermanos = 2,
        )

        val r = unirFichas(queda, listOf(absorbido))

        assertEquals("tobb-p7", r.id)
        assertEquals("99000101", r.dni, "T9: el DNI es el del que queda")
        assertEquals("ANA", r.nombre)
        assertEquals("111", r.telefono, "nunca se pisa un dato cargado")
        assertEquals("OS QUEDA", r.obraSocial)
        assertEquals("ana@ejemplo.test", r.mail)
        assertEquals(Sexo.F, r.sexo)
        assertEquals(LocalDate(2015, 3, 1), r.fechaNacimiento)
        assertEquals("MADRE PRUEBA", r.nombreMadre)
        assertEquals("333", r.telefonoMadre)
        assertEquals("PADRE PRUEBA", r.nombrePadre)
        assertEquals("444", r.telefonoPadre)
        assertEquals(2, r.cantidadHermanos)
    }

    @Test
    fun rf8_un_vacio_se_completa_con_el_primer_absorbido_que_lo_tiene_en_el_orden_dado() {
        val queda = Paciente("tobb-p7", "99000101", "ANA", "PRUEBA")
        val primero = Paciente("a", "99000101", "", "", telefono = "", domicilio = "CALLE PRUEBA 1")
        val segundo = Paciente("b", "99000101", "", "", telefono = "555", domicilio = "CALLE PRUEBA 2")

        val r = unirFichas(queda, listOf(primero, segundo))

        assertEquals("555", r.telefono)
        assertEquals("CALLE PRUEBA 1", r.domicilio)
    }

    @Test
    fun rf8_si_el_que_queda_no_tiene_nombre_ni_dni_los_toma_de_un_absorbido() {
        val queda = Paciente("uuid-1", "", "", "")
        val r = unirFichas(queda, listOf(Paciente("b", "99000101", "ANA", "PRUEBA")))

        assertEquals("uuid-1", r.id)
        assertEquals("99000101", r.dni)
        assertEquals("ANA", r.nombre)
        assertEquals("PRUEBA", r.apellido)
    }

    @Test
    fun rf8_sin_absorbidos_queda_igual() {
        val queda = Paciente("tobb-p7", "99000101", "ANA", "PRUEBA", nota = "nota")

        assertEquals(queda, unirFichas(queda, emptyList()))
    }

    @Test
    fun rf8b_notas_distintas_quedan_una_debajo_de_la_otra_sin_repetir_las_iguales() {
        val queda = Paciente("tobb-p7", "99000101", "ANA", "PRUEBA", nota = "no cobrar")
        val absorbidos = listOf(
            Paciente("a", "99000101", "", "", nota = "  no cobrar "),
            Paciente("b", "99000101", "", "", nota = "llamar a la madre"),
            Paciente("c", "99000101", "", "", nota = ""),
            Paciente("d", "99000101", "", "", nota = "llamar a la madre"),
        )

        assertEquals("no cobrar\nllamar a la madre", unirFichas(queda, absorbidos).nota)
    }

    @Test
    fun rf8b_si_el_que_queda_no_tiene_nota_queda_la_de_los_absorbidos() {
        val queda = Paciente("tobb-p7", "99000101", "ANA", "PRUEBA")
        val absorbidos = listOf(Paciente("a", "99000101", "", "", nota = "uno"), Paciente("b", "99000101", "", "", nota = "dos"))

        assertEquals("uno\ndos", unirFichas(queda, absorbidos).nota)
    }

    // ---- avisos ----

    @Test
    fun el_aviso_de_paciente_existente_es_claro() {
        assertEquals("Ese paciente ya existía en el sistema: se asoció a tu lista.", avisoDePacienteYaExistia())
    }
}
