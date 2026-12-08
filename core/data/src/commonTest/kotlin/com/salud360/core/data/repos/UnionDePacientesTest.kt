package com.salud360.core.data.repos

import com.salud360.core.model.pacientes.Sexo
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 009, T1: reglas puras de identidad (DNI, fecha y sexo) y plan de unión de los registros de paciente del
 * dispositivo. Ni red ni base. Los DNI (`99000xxx`) y los ids son inventados.
 */
class UnionDePacientesTest {

    private val dni = "99000100"

    private fun turnos(n: Long, dni: String = this.dni, fecha: String? = null, sexo: String? = null, updatedAt: Long = 50,
                       fichas: Map<String, String> = emptyMap()) =
        RegistroParaUnir(id = "tobb-p$n", dni = dni, fechaNacimiento = fecha, sexo = sexo, updatedAt = updatedAt, fichas = fichas)

    private fun cartera(esp: String, ficha: Long, dni: String = this.dni, fecha: String? = null, sexo: String? = null,
                        updatedAt: Long = 100, numeroTurnos: Long? = null) =
        RegistroParaUnir(id = "hc-$esp-p$ficha", dni = dni, fechaNacimiento = fecha, sexo = sexo, updatedAt = updatedAt,
            numeroTurnos = numeroTurnos, fichas = mapOf(esp to ficha.toString()))

    private fun local(id: String, dni: String = this.dni, fecha: String? = null, updatedAt: Long = 200, numeroTurnos: Long? = null,
                      pendienteDeTurnos: Boolean = false, datosDeHcSinFicha: Boolean = false, gemelaDe: String? = null,
                      fichas: Map<String, String> = emptyMap()) =
        RegistroParaUnir(id = id, dni = dni, fechaNacimiento = fecha, updatedAt = updatedAt, numeroTurnos = numeroTurnos,
            pendienteDeTurnos = pendienteDeTurnos, datosDeHcSinFicha = datosDeHcSinFicha, gemelaDe = gemelaDe, fichas = fichas)

    private fun <T> permutaciones(lista: List<T>): List<List<T>> =
        if (lista.size <= 1) listOf(lista)
        else lista.indices.flatMap { i -> permutaciones(lista.filterIndexed { j, _ -> j != i }).map { listOf(lista[i]) + it } }

    /** RF-5 y el orden: el plan es el mismo con los registros en cualquier orden. */
    private fun planEnCualquierOrden(registros: List<RegistroParaUnir>, ocupados: Set<String> = emptySet()): List<AccionDeUnion> {
        val planes = permutaciones(registros).map { planDeUnion(it, ocupados) }
        planes.forEach { assertEquals(planes.first(), it, "el plan no puede depender del orden de los registros") }
        return planes.first()
    }

    // ---------- DNI normalizado y válido (RF-1, RF-2) ----------

    @Test
    fun el_dni_se_normaliza_sin_puntos_espacios_ni_ceros_a_la_izquierda() {
        assertEquals("99000100", dniNormalizado("99.000.100"))
        assertEquals("99000100", dniNormalizado(" 99 000 100 "))
        assertEquals("99000100", dniNormalizado("099.000.100"))
        assertEquals("1000", dniNormalizado("1000"))
        assertEquals("2147483647", dniNormalizado("2147483647"))
    }

    @Test
    fun un_dni_no_valido_no_tiene_forma_normalizada() {
        listOf("", "  ", "0", "000", "1", "999", "99999", "99.999", "-99000100", "99000100A", "99/000/100", "2147483648")
            .forEach { assertNull(dniNormalizado(it), "«$it» no es un DNI válido") }
    }

    // ---------- Fecha de nacimiento ----------

    @Test
    fun la_fecha_vacia_de_las_webs_y_la_ilegible_cuentan_como_vacias() {
        listOf(null, "", "  ", "1000-01-01", "0000-00-00", "1000-01-01 00:00:00", "0000-00-00 00:00:00", "basura", "2015-13-45")
            .forEach { assertNull(fechaParaUnir(it), "«$it» cuenta como sin fecha") }
    }

    @Test
    fun la_fecha_se_compara_solo_por_dia_mes_y_anio() {
        assertEquals(LocalDate(2015, 3, 1), fechaParaUnir("2015-03-01"))
        assertEquals(LocalDate(2015, 3, 1), fechaParaUnir("2015-03-01 00:00:00"))
        assertEquals(LocalDate(2015, 3, 1), fechaParaUnir(" 2015-03-01T10:20:00 "))
        assertTrue(fechasCompatibles("2015-03-01", "2015-03-01 00:00:00"))
    }

    @Test
    fun dos_fechas_son_compatibles_si_son_iguales_o_alguna_esta_vacia() {
        assertTrue(fechasCompatibles("2015-03-01", null))
        assertTrue(fechasCompatibles("1000-01-01", "2015-03-01"))
        assertTrue(fechasCompatibles(null, null))
        assertFalse(fechasCompatibles("2015-03-01", "2015-03-02"))
    }

    // ---------- Sexo ----------

    @Test
    fun el_sexo_se_reconoce_sin_mayusculas_ni_tildes() {
        listOf("M", "m", " masculino ", "Varón", "VARON", "hombre", "Hombre").forEach { assertEquals(Sexo.M, sexoParaUnir(it), "«$it»") }
        listOf("F", "f", "Femenino", "MUJER", "mujer").forEach { assertEquals(Sexo.F, sexoParaUnir(it), "«$it»") }
    }

    @Test
    fun el_sexo_sin_cargar_o_con_un_codigo_desconocido_cuenta_como_vacio() {
        listOf(null, "", " ", "X", "otro", "1", "2", "?").forEach { assertNull(sexoParaUnir(it), "«$it» cuenta como sin sexo") }
    }

    @Test
    fun dos_sexos_son_compatibles_si_son_iguales_o_alguno_esta_vacio() {
        assertTrue(sexosCompatibles("M", "masculino"))
        assertTrue(sexosCompatibles("F", null))
        assertTrue(sexosCompatibles("7", "M"))
        assertFalse(sexosCompatibles("M", "F"))
    }

    // ---------- Grupos por DNI (T9) ----------

    @Test
    fun los_grupos_por_dni_usan_el_dni_normalizado_y_dejan_afuera_los_invalidos() {
        val grupos = gruposPorDni(listOf(
            turnos(1, dni = "99.000.100"), cartera("pediatria", 10, dni = "99000100"),
            cartera("clinica", 5, dni = "1"), local("uuid-a", dni = ""),
        ))

        assertEquals(mapOf("99000100" to listOf("hc-pediatria-p10", "tobb-p1")), grupos)
    }

    @Test
    fun un_registro_unido_cuenta_en_los_grupos_solo_con_el_dni_de_su_principal() {
        // El satélite quedó unido por número de turnos con otro DNI: ese DNI no forma grupo (T9).
        val grupos = gruposPorDni(listOf(
            turnos(1), local("hc-pediatria-p20", dni = "99000200", gemelaDe = "tobb-p1", fichas = mapOf("pediatria" to "20")),
            cartera("clinica", 5, dni = "99000200"),
        ))

        assertEquals(mapOf("99000100" to listOf("tobb-p1"), "99000200" to listOf("hc-clinica-p5")), grupos)
    }

    @Test
    fun t9_un_registro_con_el_dni_de_un_satelite_no_se_une_por_ese_dni() {
        val plan = planDeUnion(listOf(
            turnos(1), local("hc-pediatria-p20", dni = "99000200", gemelaDe = "tobb-p1", fichas = mapOf("pediatria" to "20")),
            cartera("clinica", 5, dni = "99000200"),
        ))

        assertEquals(emptyList(), plan)
    }

    // ---------- RF-3: unir el grupo unible ----------

    @Test
    fun rf3_el_paciente_de_turnos_y_su_ficha_de_pediatria_sin_vinculo_se_unen_con_una_sola_fecha_cargada() {
        val plan = planEnCualquierOrden(listOf(turnos(1, dni = "99.000.100"), cartera("pediatria", 10, fecha = "2015-03-01", sexo = "M")))

        assertEquals(listOf<AccionDeUnion>(Absorber(origen = "hc-pediatria-p10", destino = "tobb-p1")), plan)
    }

    @Test
    fun rf3_turnos_cartera_de_pediatria_y_alta_en_la_app_quedan_en_un_registro() {
        val plan = planEnCualquierOrden(listOf(
            cartera("pediatria", 10, fecha = "2015-03-01"), turnos(1, sexo = "F"), local("uuid-a", fecha = "2015-03-01 00:00:00"),
        ))

        assertEquals(setOf<AccionDeUnion>(Absorber("hc-pediatria-p10", "tobb-p1"), Absorber("uuid-a", "tobb-p1")), plan.toSet())
    }

    @Test
    fun el_nombre_no_se_compara() {
        val a = turnos(1).copy(nombre = "PRUEBA", apellido = "UNO")
        val b = cartera("pediatria", 10).copy(nombre = "OTRO", apellido = "DISTINTO")

        assertEquals(listOf<AccionDeUnion>(Absorber("hc-pediatria-p10", "tobb-p1")), planDeUnion(listOf(a, b)))
    }

    @Test
    fun un_registro_solo_o_con_dni_invalido_no_genera_nada() {
        assertEquals(emptyList(), planDeUnion(listOf(turnos(1))))
        assertEquals(emptyList(), planEnCualquierOrden(listOf(cartera("pediatria", 10, dni = "1"), cartera("clinica", 5, dni = "1"))))
        assertEquals(emptyList(), planEnCualquierOrden(listOf(local("uuid-a", dni = "0"), local("uuid-b", dni = "0"))))
    }

    // ---------- RF-4: dos números de turnos ----------

    @Test
    fun rf4_dos_pacientes_de_turnos_con_el_mismo_dni_no_se_unen_por_documento() {
        val plan = planEnCualquierOrden(listOf(turnos(1), turnos(2), cartera("pediatria", 10)))

        assertEquals(emptyList(), plan)
    }

    @Test
    fun rf4_fichas_vinculadas_por_la_web_con_numeros_distintos_no_se_unen() {
        val plan = planEnCualquierOrden(listOf(
            cartera("pediatria", 10, numeroTurnos = 1), cartera("pediatria", 20, numeroTurnos = 2),
        ))

        assertEquals(emptyList(), plan)
    }

    // ---------- RF-5: fecha o sexo no compatibles ----------

    @Test
    fun rf5_madre_e_hijo_con_el_mismo_dni_y_fechas_distintas_no_se_unen() {
        val plan = planEnCualquierOrden(listOf(
            cartera("clinica", 5, fecha = "1985-06-10"), cartera("pediatria", 10, fecha = "2015-03-01"),
        ))

        assertEquals(emptyList(), plan)
    }

    @Test
    fun rf5_a_sin_fecha_b_y_c_con_fechas_distintas_no_se_une_ninguno_en_ningun_orden() {
        val plan = planEnCualquierOrden(listOf(
            turnos(1), cartera("pediatria", 10, fecha = "2015-03-01"), cartera("clinica", 5, fecha = "1985-06-10"),
        ))

        assertEquals(emptyList(), plan)
    }

    @Test
    fun rf5_sexos_cargados_y_distintos_no_se_unen() {
        val plan = planEnCualquierOrden(listOf(
            cartera("pediatria", 10, fecha = "2015-03-01", sexo = "M"), cartera("pediatria", 20, fecha = "2015-03-01", sexo = "femenino"),
        ))

        assertEquals(emptyList(), plan)
    }

    @Test
    fun rf5_un_codigo_de_sexo_desconocido_no_frena_la_union() {
        val plan = planDeUnion(listOf(turnos(1, sexo = "M"), cartera("pediatria", 10, sexo = "9")))

        assertEquals(listOf<AccionDeUnion>(Absorber("hc-pediatria-p10", "tobb-p1")), plan)
    }

    // ---------- RF-6 y RF-7: número de turnos ----------

    @Test
    fun rf6_el_numero_de_turnos_une_aunque_difieran_fecha_sexo_y_dni() {
        val plan = planEnCualquierOrden(listOf(
            turnos(1, fecha = "2015-03-01", sexo = "M"),
            cartera("pediatria", 10, dni = "99000300", fecha = "2014-01-01", sexo = "F", numeroTurnos = 1),
        ))

        assertEquals(listOf<AccionDeUnion>(Absorber("hc-pediatria-p10", "tobb-p1")), plan)
    }

    @Test
    fun rf6_el_numero_de_turnos_une_aunque_el_dni_no_sea_valido() {
        val plan = planDeUnion(listOf(turnos(1), cartera("pediatria", 10, dni = "1", numeroTurnos = 1)))

        assertEquals(listOf<AccionDeUnion>(Absorber("hc-pediatria-p10", "tobb-p1")), plan)
    }

    @Test
    fun rf7_el_alta_de_la_app_que_recibe_su_numero_de_turnos_se_une_con_el_registro_de_turnos() {
        // Aunque el alta esté desde antes en el dispositivo, queda el registro de turnos.
        val plan = planEnCualquierOrden(listOf(local("uuid-a", updatedAt = 1, numeroTurnos = 1), turnos(1, updatedAt = 500)))

        assertEquals(listOf<AccionDeUnion>(Absorber("uuid-a", "tobb-p1")), plan)
    }

    @Test
    fun el_numero_de_turnos_sale_del_id_si_no_se_informa_aparte() {
        assertEquals(7L, turnos(7).numeroTurnos)
        assertNull(local("uuid-a").numeroTurnos)
        assertNull(RegistroParaUnir(id = "tobb-m7", dni = dni).numeroTurnos)
    }

    // ---------- RF-10b: registro entero fuera ----------

    @Test
    fun rf10b_un_registro_con_el_alta_o_una_edicion_sin_confirmar_no_se_une() {
        assertEquals(emptyList(), planEnCualquierOrden(listOf(turnos(1), local("uuid-a", pendienteDeTurnos = true))))
    }

    @Test
    fun rf10b_un_registro_con_datos_de_una_hc_sin_ficha_no_se_une() {
        assertEquals(emptyList(), planEnCualquierOrden(listOf(turnos(1), local("uuid-a", datosDeHcSinFicha = true))))
    }

    @Test
    fun rf10b_tampoco_se_une_por_numero_de_turnos() {
        assertEquals(emptyList(), planDeUnion(listOf(turnos(1), local("uuid-a", numeroTurnos = 1, pendienteDeTurnos = true))))
        assertEquals(emptyList(), planDeUnion(listOf(turnos(1, fichas = emptyMap()).copy(pendienteDeTurnos = true), local("uuid-a", numeroTurnos = 1))))
    }

    @Test
    fun rf10b_los_demas_del_grupo_se_unen_y_el_bloqueado_queda_aparte() {
        val plan = planEnCualquierOrden(listOf(turnos(1), cartera("pediatria", 10), local("uuid-a", pendienteDeTurnos = true)))

        assertEquals(listOf<AccionDeUnion>(Absorber("hc-pediatria-p10", "tobb-p1")), plan)
    }

    @Test
    fun rf10b_un_bloqueado_incompatible_igual_frena_al_grupo() {
        // Con todos los datos a la vista no es unible: no depende de cuándo se confirma el alta.
        val plan = planDeUnion(listOf(turnos(1), cartera("pediatria", 10, fecha = "2015-03-01"),
            local("uuid-a", fecha = "1985-06-10", pendienteDeTurnos = true)))

        assertEquals(emptyList(), plan)
    }

    // ---------- RF-30: ocupados ----------

    @Test
    fun rf30_un_registro_con_la_consulta_abierta_o_un_envio_en_curso_no_se_une() {
        assertEquals(emptyList(), planDeUnion(listOf(turnos(1), cartera("pediatria", 10)), ocupados = setOf("hc-pediatria-p10")))
        assertEquals(emptyList(), planDeUnion(listOf(turnos(1), cartera("pediatria", 10)), ocupados = setOf("tobb-p1")))
    }

    @Test
    fun rf30_los_demas_se_unen_y_el_ocupado_espera_a_la_pasada_siguiente() {
        val registros = listOf(turnos(1), cartera("pediatria", 10), cartera("clinica", 5))

        val conOcupado = planEnCualquierOrden(registros, ocupados = setOf("hc-clinica-p5"))
        assertEquals(listOf<AccionDeUnion>(Absorber("hc-pediatria-p10", "tobb-p1")), conOcupado)

        // Pasada siguiente: la cartera de pediatría ya no está (absorbida) y la de clínica se liberó.
        val despues = planDeUnion(listOf(turnos(1, fichas = mapOf("pediatria" to "10")), cartera("clinica", 5)))
        assertEquals(listOf<AccionDeUnion>(Absorber("hc-clinica-p5", "tobb-p1")), despues)
    }

    // ---------- Prioridad (RF-8, PD2) ----------

    @Test
    fun prioridad_sin_turnos_queda_el_de_menor_updated_at() {
        val plan = planEnCualquierOrden(listOf(cartera("pediatria", 10, updatedAt = 300), cartera("clinica", 5, updatedAt = 100)))

        assertEquals(listOf<AccionDeUnion>(Absorber("hc-pediatria-p10", "hc-clinica-p5")), plan)
    }

    @Test
    fun prioridad_a_igual_updated_at_queda_el_id_menor() {
        val plan = planEnCualquierOrden(listOf(cartera("pediatria", 10, updatedAt = 100), cartera("clinica", 5, updatedAt = 100)))

        assertEquals(listOf<AccionDeUnion>(Absorber("hc-pediatria-p10", "hc-clinica-p5")), plan)
    }

    @Test
    fun prioridad_el_de_turnos_gana_aunque_sea_mas_nuevo() {
        val plan = planEnCualquierOrden(listOf(turnos(1, updatedAt = 900), cartera("pediatria", 10, updatedAt = 1)))

        assertEquals(listOf<AccionDeUnion>(Absorber("hc-pediatria-p10", "tobb-p1")), plan)
    }

    @Test
    fun prioridad_ordena_turnos_despues_menor_updated_at_despues_id() {
        val orden = listOf(
            cartera("pediatria", 10, updatedAt = 5), local("uuid-b", updatedAt = 1), turnos(2, updatedAt = 9),
            local("uuid-a", updatedAt = 1), local("uuid-c", updatedAt = 1, numeroTurnos = 2),
        ).sortedWith(prioridadDeUnion).map { it.id }

        assertEquals(listOf("tobb-p2", "uuid-c", "uuid-a", "uuid-b", "hc-pediatria-p10"), orden)
    }

    // ---------- Absorber o satélite (RF-15, fichas gemelas) ----------

    @Test
    fun rf15_dos_fichas_distintas_de_la_misma_hc_quedan_como_principal_y_satelite() {
        val plan = planEnCualquierOrden(listOf(
            cartera("pediatria", 10, updatedAt = 100, fecha = "2015-03-01"), cartera("pediatria", 20, updatedAt = 300),
        ))

        assertEquals(listOf<AccionDeUnion>(Satelite(origen = "hc-pediatria-p20", principal = "hc-pediatria-p10")), plan)
    }

    @Test
    fun rf15_fichas_de_hc_distintas_se_absorben() {
        val plan = planDeUnion(listOf(cartera("pediatria", 10, updatedAt = 100), cartera("clinica", 5, updatedAt = 300)))

        assertEquals(listOf<AccionDeUnion>(Absorber("hc-clinica-p5", "hc-pediatria-p10")), plan)
    }

    @Test
    fun rf15_la_misma_ficha_en_dos_registros_se_absorbe() {
        val plan = planDeUnion(listOf(turnos(1, fichas = mapOf("pediatria" to "10")), cartera("pediatria", 10)))

        assertEquals(listOf<AccionDeUnion>(Absorber("hc-pediatria-p10", "tobb-p1")), plan)
    }

    @Test
    fun rf15_con_turnos_y_dos_gemelas_una_se_absorbe_y_la_otra_queda_satelite() {
        val plan = planEnCualquierOrden(listOf(
            turnos(1), cartera("pediatria", 10, updatedAt = 100), cartera("pediatria", 20, updatedAt = 300),
        ))

        assertEquals(listOf(Absorber("hc-pediatria-p10", "tobb-p1"), Satelite("hc-pediatria-p20", "tobb-p1")), plan)
    }

    @Test
    fun rf15_un_registro_con_la_ficha_de_un_satelite_se_absorbe_en_el_satelite() {
        // La ficha 20 ya es del satélite: lo de esa ficha sigue junto, y la ficha de clínica se va con ella.
        val plan = planDeUnion(listOf(
            turnos(1, fichas = mapOf("pediatria" to "10")),
            local("hc-pediatria-p20", gemelaDe = "tobb-p1", fichas = mapOf("pediatria" to "20")),
            local("uuid-a", fichas = mapOf("pediatria" to "20", "clinica" to "5")),
        ))

        assertEquals(listOf<AccionDeUnion>(Absorber("uuid-a", "hc-pediatria-p20")), plan)
    }

    @Test
    fun rf15_vale_igual_para_odontologia() {
        val plan = planEnCualquierOrden(listOf(
            cartera("odontologia", 3, updatedAt = 100), cartera("odontologia", 4, updatedAt = 200),
        ))

        assertEquals(listOf<AccionDeUnion>(Satelite("hc-odontologia-p4", "hc-odontologia-p3")), plan)
    }

    @Test
    fun rf19_gemelas_no_unibles_quedan_separadas() {
        val plan = planEnCualquierOrden(listOf(
            cartera("odontologia", 3, fecha = "2015-03-01"), cartera("odontologia", 4, fecha = "2016-03-01"),
        ))

        assertEquals(emptyList(), plan)
    }

    // ---------- RF-8: llega el de turnos a un grupo ya unido ----------

    @Test
    fun rf8_si_despues_llega_el_registro_de_turnos_pasa_a_ser_el_principal() {
        val plan = planEnCualquierOrden(listOf(
            local("hc-pediatria-p10", updatedAt = 100, fichas = mapOf("pediatria" to "10")),
            local("hc-pediatria-p20", updatedAt = 300, gemelaDe = "hc-pediatria-p10", fichas = mapOf("pediatria" to "20")),
            turnos(1, updatedAt = 900),
        ))

        assertEquals(listOf(Absorber("hc-pediatria-p10", "tobb-p1"), Satelite("hc-pediatria-p20", "tobb-p1")), plan)
    }

    // ---------- RF-13: una unión hecha no se deshace ----------

    @Test
    fun rf13_un_grupo_ya_unido_sin_nada_nuevo_no_genera_acciones() {
        val plan = planDeUnion(listOf(
            turnos(1, fichas = mapOf("pediatria" to "10")),
            local("hc-pediatria-p20", gemelaDe = "tobb-p1", fichas = mapOf("pediatria" to "20")),
        ))

        assertEquals(emptyList(), plan)
    }

    @Test
    fun rf13_si_cambian_los_datos_de_un_grupo_ya_unido_no_se_separa() {
        val plan = planDeUnion(listOf(
            turnos(1, fecha = "2015-03-01", sexo = "M", fichas = mapOf("pediatria" to "10")),
            local("hc-pediatria-p20", dni = "99000999", fecha = "1990-01-01", gemelaDe = "tobb-p1", fichas = mapOf("pediatria" to "20"))
                .copy(sexo = "F"),
        ))

        assertEquals(emptyList(), plan)
    }

    @Test
    fun rf13_un_registro_nuevo_incompatible_con_un_grupo_ya_unido_queda_aparte() {
        // A y B ya unidos (A con la fecha que completó B); llega C con otra fecha (caso límite de la spec).
        val plan = planEnCualquierOrden(listOf(turnos(1, fecha = "2015-03-01"), cartera("clinica", 5, fecha = "1985-06-10")))

        assertEquals(emptyList(), plan)
    }

    @Test
    fun rf13_un_registro_nuevo_incompatible_con_un_satelite_queda_aparte() {
        val plan = planDeUnion(listOf(
            turnos(1, fichas = mapOf("pediatria" to "10")),
            local("hc-pediatria-p20", fecha = "2015-03-01", gemelaDe = "tobb-p1", fichas = mapOf("pediatria" to "20")),
            cartera("clinica", 5, fecha = "1985-06-10"),
        ))

        assertEquals(emptyList(), plan)
    }

    @Test
    fun aplicar_el_plan_y_volver_a_calcularlo_no_genera_nada_nuevo() {
        val antes = listOf(turnos(1), cartera("pediatria", 10, updatedAt = 100), cartera("pediatria", 20, updatedAt = 300), cartera("clinica", 5))
        val plan = planDeUnion(antes)

        val absorbidos = plan.filterIsInstance<Absorber>().map { it.origen }.toSet()
        val satelites = plan.filterIsInstance<Satelite>().associate { it.origen to it.principal }
        val fichasDelDestino = plan.filterIsInstance<Absorber>().groupBy { it.destino }
            .mapValues { (_, acciones) -> acciones.flatMap { a -> antes.first { it.id == a.origen }.fichas.entries }.associate { it.key to it.value } }
        val despues = antes.filterNot { it.id in absorbidos }.map {
            it.copy(gemelaDe = satelites[it.id] ?: it.gemelaDe, fichas = it.fichas + fichasDelDestino[it.id].orEmpty())
        }

        assertEquals(emptyList(), planDeUnion(despues))
    }
}
