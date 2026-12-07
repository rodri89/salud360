package com.salud360.core.data.admin

import com.salud360.core.data.network.TobbException
import com.salud360.core.model.TobbIds
import com.salud360.core.model.auth.Rol
import com.salud360.core.model.turnos.Consultorio
import com.salud360.core.model.turnos.EspecialidadTurnos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 007 (T4): las reglas puras del catálogo de especialidades y consultorios de turnos que usa el panel del
 * administrador: nombre normalizado (igual que turnos), elegibles, filas de la pestaña, etiquetas distinguibles, avisos,
 * confirmación de «Desactivar», motivos de los errores de turnos y la fusión del inicio de sesión.
 */
class CatalogoDeTurnosTest {
    private val local = "http://localhost:8888/TurnosOnlineBB/TurnosImage/public/index.php"
    private val produccion = "https://turnosonlinebb.com"

    private fun esp(n: Long, nombre: String, activo: Boolean = true) = EspecialidadTurnos(TobbIds.especialidad(n), nombre, activo = activo)
    private fun con(n: Long, nombre: String, activo: Boolean = true) = Consultorio(TobbIds.consultorio(n), nombre, activo = activo)

    // ---------- Nombre normalizado (RF-16 a RF-18: la misma regla que turnos) ----------

    @Test
    fun el_nombre_normalizado_ignora_tildes_mayusculas_y_espacios_y_conserva_la_enie() {
        assertEquals("odontologia", normalizarNombre(" Odontología "))
        assertEquals("odontologia", normalizarNombre("ODONTOLOGIA"))
        assertEquals("clinica medica", normalizarNombre("Clínica \t  Médica"))
        assertEquals("linguistica", normalizarNombre("Lingüística"))
        assertEquals("aeiou aeiou", normalizarNombre("áéíóú ÁÉÍÓÚ"))
        assertEquals("aeiou", normalizarNombre("àèìòù"))
        assertEquals("peña", normalizarNombre("PEÑA"))
        assertTrue(normalizarNombre("Peña") != normalizarNombre("Pena"))
        assertEquals("", normalizarNombre("   "))
    }

    // ---------- Elegibles (RF-1, RF-9) ----------

    private val especialidades = listOf(esp(3, "Pediatría"), esp(7, "Odontología", activo = false), esp(9, "Clínica Médica"), esp(12, "Cardiología"))
    private val vigenciaLocal = Vigencia(local, setOf(TobbIds.especialidad(3), TobbIds.especialidad(7), TobbIds.especialidad(9)))

    @Test
    fun elegibles_son_las_activas_vigentes_del_turnos_actual_ordenadas_por_nombre() {
        assertEquals(listOf("Clínica Médica", "Pediatría"), elegibles(especialidades, vigenciaLocal, local).map { it.nombre })
    }

    @Test
    fun con_el_catalogo_de_otro_turnos_o_sin_catalogo_no_hay_nada_elegible() {
        assertTrue(elegibles(especialidades, vigenciaLocal, produccion).isEmpty())
        assertTrue(elegibles(especialidades, null, local).isEmpty())
        assertTrue(elegibles(especialidades, Vigencia(null, vigenciaLocal.ids), local).isEmpty())
    }

    @Test
    fun el_mismo_turnos_se_reconoce_aunque_cambie_la_barra_final() {
        assertEquals(2, elegibles(especialidades, vigenciaLocal, "$local/").size)
        assertTrue(mismoTurnos(" $local/ ", local))
        assertFalse(mismoTurnos(local, produccion))
    }

    @Test
    fun los_consultorios_elegibles_tambien_son_vigentes_y_activos() {
        val consultorios = listOf(con(3, "Dique Inventado 433"), con(4, "Rincón Inventado 615", activo = false), con(5, "Alameda Inventada 104"), con(6, "Fuera"))
        val vigencia = Vigencia(local, setOf(TobbIds.consultorio(3), TobbIds.consultorio(4), TobbIds.consultorio(5)))
        assertEquals(listOf("Alameda Inventada 104", "Dique Inventado 433"), elegibles(consultorios, vigencia, local).map { it.nombre })
        assertTrue(elegibles(consultorios, vigencia, produccion).isEmpty())
    }

    // ---------- Filas de la pestaña (RF-2) ----------

    @Test
    fun la_pestania_muestra_las_vigentes_activas_e_inactivas_con_su_estado() {
        val filas = filasDeLaPestania(especialidades, vigenciaLocal, local)
        assertEquals(
            listOf(
                FilaDelCatalogo(TobbIds.especialidad(9), "Clínica Médica", activo = true, estado = "Activa"),
                FilaDelCatalogo(TobbIds.especialidad(7), "Odontología", activo = false, estado = "Inactiva"),
                FilaDelCatalogo(TobbIds.especialidad(3), "Pediatría", activo = true, estado = "Activa"),
            ),
            filas,
        )
        assertTrue(filasDeLaPestania(especialidades, vigenciaLocal, produccion).isEmpty())
    }

    @Test
    fun la_pestania_de_consultorios_muestra_los_vigentes_activos_e_inactivos() {
        val consultorios = listOf(con(3, "Dique Inventado 433"), con(4, "Alameda Inventada 104", activo = false), con(6, "Fuera"))
        val vigencia = Vigencia(local, setOf(TobbIds.consultorio(3), TobbIds.consultorio(4)))
        assertEquals(listOf("Alameda Inventada 104", "Dique Inventado 433"), consultoriosDeLaPestania(consultorios, vigencia, local).map { it.nombre })
        assertTrue(consultoriosDeLaPestania(consultorios, vigencia, produccion).isEmpty())
    }

    @Test
    fun el_aviso_de_otro_turnos_sale_solo_si_el_catalogo_es_de_otro() {
        assertEquals("La lista es de otro turnos: tocá Actualizar (hace falta conexión)", avisoDeOtroTurnos(vigenciaLocal, produccion))
        assertNull(avisoDeOtroTurnos(vigenciaLocal, local))
        assertNull(avisoDeOtroTurnos(null, local), "sin ningún catálogo no es «de otro turnos»")
    }

    // ---------- Etiquetas distinguibles (RF-10) ----------

    @Test
    fun los_nombres_repetidos_se_distinguen_en_el_orden_de_turnos() {
        val lista = listOf(esp(8, "Odontología"), esp(2, "Pediatría"), esp(5, " ODONTOLOGIA "))
        assertEquals(
            mapOf(TobbIds.especialidad(8) to "Odontología (2)", TobbIds.especialidad(2) to "Pediatría", TobbIds.especialidad(5) to "ODONTOLOGIA (1)"),
            etiquetasDistinguibles(lista),
        )
    }

    @Test
    fun sin_repetidos_las_etiquetas_son_los_nombres() {
        assertEquals(mapOf(TobbIds.consultorio(3) to "Dique Inventado 433"), etiquetasDistinguibles(listOf(con(3, "Dique Inventado 433"))))
        // Dos consultorios «Dique Inventado 433» (como en el turnos local): se distinguen.
        assertEquals(
            listOf("Dique Inventado 433 (1)", "Dique Inventado 433 (2)"),
            etiquetasDistinguibles(listOf(con(8, "Dique Inventado 433"), con(3, "Dique Inventado 433"))).let { listOf(it.getValue(TobbIds.consultorio(3)), it.getValue(TobbIds.consultorio(8))) },
        )
    }

    // ---------- Lo elegido y los avisos del alta (RF-11, RF-12) ----------

    @Test
    fun lo_elegido_vale_por_su_identidad_y_si_no_es_elegible_se_avisa() {
        val elegibles = elegibles(especialidades, vigenciaLocal, local)
        assertTrue(esElegible(TobbIds.especialidad(3), elegibles))
        assertFalse(esElegible(TobbIds.especialidad(7), elegibles), "inactiva")
        assertFalse(esElegible("e-local-123", elegibles), "creada solo en el dispositivo")
        assertFalse(esElegible(null, elegibles))
        assertEquals(
            "La especialidad «Odontología» no está disponible en turnos: tocá Actualizar en Especialidades o agregala desde ahí",
            avisoEspecialidadNoElegible("Odontología"),
        )
        assertEquals("El consultorio «Dique Inventado 433» no está en turnos: tocá Actualizar", avisoConsultorioNoElegible("Dique Inventado 433"))
    }

    @Test
    fun sin_elegibles_solo_se_frena_el_alta_de_un_medico() {
        assertEquals(
            "No hay especialidades activas en turnos. Agregá una desde la pestaña Especialidades",
            avisoSinElegibles(Rol.MEDICO, hayEspecialidades = false, hayConsultorios = true),
        )
        assertEquals("No hay consultorios en turnos", avisoSinElegibles(Rol.MEDICO, hayEspecialidades = true, hayConsultorios = false))
        assertEquals(
            "No hay especialidades activas en turnos. Agregá una desde la pestaña Especialidades",
            avisoSinElegibles(Rol.MEDICO, hayEspecialidades = false, hayConsultorios = false),
        )
        assertNull(avisoSinElegibles(Rol.MEDICO, hayEspecialidades = true, hayConsultorios = true))
        assertNull(avisoSinElegibles(Rol.SECRETARIA, hayEspecialidades = false, hayConsultorios = false))
        assertNull(avisoSinElegibles(Rol.ADMIN, hayEspecialidades = false, hayConsultorios = false))
    }

    // ---------- Duplicado antes de pedir (RF-16) ----------

    @Test
    fun una_activa_vigente_con_el_mismo_nombre_no_se_pide_a_turnos() {
        val elegibles = elegibles(especialidades, vigenciaLocal, local)
        assertEquals("Pediatría", duplicadoLocal(" PEDIATRIA ", elegibles)?.nombre)
        assertNull(duplicadoLocal("Odontología", elegibles), "inactiva: se pide a turnos, que la reactiva (RF-17)")
        assertNull(duplicadoLocal("Cardiología", elegibles), "no vigente")
        assertEquals("Ya existe la especialidad «Pediatría»", avisoDuplicadoLocal("Pediatría"))
    }

    // ---------- Confirmación de «Desactivar» (RF-25) ----------

    @Test
    fun la_confirmacion_dice_la_cantidad_y_de_donde_sale() {
        assertEquals(
            "Los pacientes no van a poder elegir «Odontología» para pedir turno y no se va a poder asignar a médicos nuevos. " +
                "Los médicos activos que ya la tienen (3, según turnos) no cambian.",
            textoConfirmacionDesactivar("Odontología", cantidadTurnos = 3, cantidadLocal = 1),
        )
        assertEquals(
            "Los pacientes no van a poder elegir «Odontología» para pedir turno y no se va a poder asignar a médicos nuevos. " +
                "Los médicos activos que ya la tienen (1, según este dispositivo) no cambian.",
            textoConfirmacionDesactivar("Odontología", cantidadTurnos = null, cantidadLocal = 1),
        )
        assertTrue(textoConfirmacionDesactivar("X", cantidadTurnos = 0, cantidadLocal = 5).contains("(0, según turnos)"))
    }

    // ---------- Motivos de turnos (RF-6, RF-18, RF-19, RF-20, RF-27, RF-28) ----------

    private fun e(status: Int, codigo: String?, mensaje: String = "mensaje de turnos") = TobbException(status, codigo, mensaje)

    @Test
    fun los_motivos_al_crear() {
        val crear = AccionDeCatalogo.CREAR
        assertEquals("Sin conexión: la especialidad no se creó", motivoDeTurnos(e(0, "red"), crear, "Odontología"))
        assertEquals("Sin conexión: la especialidad no se creó", motivoDeTurnos(e(0, null), crear, "Odontología"))
        assertEquals("Ya existe la especialidad «Odontología» en turnos", motivoDeTurnos(e(409, "duplicado"), crear, "Odontología"))
        assertEquals("Este turnos todavía no permite cambiar especialidades desde la app", motivoDeTurnos(e(404, null, "Not Found"), crear, "X"))
        assertEquals("Sesión vencida: volvé a iniciar sesión", motivoDeTurnos(e(401, "token"), crear, "X"))
        assertEquals("Sesión vencida: volvé a iniciar sesión", motivoDeTurnos(e(401, "sin_token"), crear, "X"))
        assertEquals("Solo el administrador puede hacer esto en turnos", motivoDeTurnos(e(403, "sin_permiso"), crear, "X"))
        assertEquals("El nombre de la especialidad puede tener hasta 191 caracteres.", motivoDeTurnos(e(422, "datos_invalidos", "El nombre de la especialidad puede tener hasta 191 caracteres."), crear, "X"))
        assertEquals("mensaje de turnos", motivoDeTurnos(e(500, null), crear, "X"), "otro: el mensaje de turnos")
        assertEquals("algo raro", motivoDeTurnos(IllegalStateException("algo raro"), crear, "X"))
    }

    @Test
    fun los_motivos_al_activar_o_desactivar() {
        val cambiar = AccionDeCatalogo.CAMBIAR_ESTADO
        assertEquals("Sin conexión: no se cambió la especialidad", motivoDeTurnos(e(0, "red"), cambiar, "Odontología"))
        assertEquals("La especialidad «Odontología» ya no existe en turnos", motivoDeTurnos(e(404, "especialidad_no_encontrada"), cambiar, "Odontología"))
        // El 404 sin código es «ruta no encontrada», no «especialidad no encontrada».
        assertEquals("Este turnos todavía no permite cambiar especialidades desde la app", motivoDeTurnos(e(404, null), cambiar, "Odontología"))
    }

    @Test
    fun los_motivos_al_traer_el_catalogo() {
        val traer = AccionDeCatalogo.TRAER_CATALOGO
        assertEquals("No se pudo actualizar la lista de turnos: sin conexión", motivoDeTurnos(e(0, "red"), traer, null))
        assertEquals("Este turnos todavía no permite cambiar especialidades desde la app", motivoDeTurnos(e(404, null), traer, null))
        assertEquals("No se pudo actualizar la lista de turnos: mensaje de turnos", motivoDeTurnos(e(500, null), traer, null))
        assertEquals("No se pudo actualizar la lista de turnos: sesión vencida, volvé a iniciar sesión", motivoDeTurnos(e(401, "token"), traer, null))
    }

    @Test
    fun el_404_sin_codigo_se_reconoce_aparte() {
        assertTrue(esRutaNoEncontrada(e(404, null)))
        assertTrue(esRutaNoEncontrada(e(404, "sin_ruta")), "el 404 envuelto por AgendaTurnosOnline")
        assertTrue(esRutaNoEncontrada(e(405, "sin_ruta")))
        assertFalse(esRutaNoEncontrada(e(404, "especialidad_no_encontrada")))
        assertFalse(esRutaNoEncontrada(e(500, null)))
        assertFalse(esRutaNoEncontrada(IllegalStateException()))
    }

    // ---------- Fusión del inicio de sesión (RF-5) ----------

    @Test
    fun el_inicio_de_sesion_no_cambia_el_estado_de_lo_conocido() {
        val previa = esp(7, "Odontología", activo = false).copy(codigoHc = "odontologia")
        // Llega activa (el catálogo común solo trae activas): sigue inactiva y con su HC.
        val fusion = fusionarDelInicioDeSesion(previa, esp(7, "Odontologia nueva"), vigente = true)
        assertEquals(previa, fusion, "vigente: ni el nombre ni el estado cambian")
        // No vigente: se actualiza el nombre para mostrarlo en la tarjeta, sin tocar el estado.
        assertEquals(previa.copy(nombre = "Odontologia nueva"), fusionarDelInicioDeSesion(previa, esp(7, "Odontologia nueva"), vigente = false))
    }

    @Test
    fun lo_desconocido_entra_tal_cual_para_mostrar_el_nombre() {
        val nueva = esp(20, "Deportología")
        assertEquals(nueva, fusionarDelInicioDeSesion(null, nueva, vigente = false))
    }

    @Test
    fun la_fusion_de_un_consultorio_conserva_estado_y_datos_si_es_vigente() {
        val previa = Consultorio(TobbIds.consultorio(3), "Dique Inventado 433", "Bulevar Inventado 505", "0000001", activo = false)
        val informada = Consultorio(TobbIds.consultorio(3), "Dique Inventado 433 bis", "Otra 1", "999", activo = true)
        assertEquals(previa, fusionarDelInicioDeSesion(previa, informada, vigente = true))
        assertEquals(
            previa.copy(nombre = "Dique Inventado 433 bis", direccion = "Otra 1", telefono = "999"),
            fusionarDelInicioDeSesion(previa, informada, vigente = false),
        )
        assertEquals(informada, fusionarDelInicioDeSesion(null, informada, vigente = false))
    }

    // ---------- T6b: consultorios (RF-35, RF-37, RF-38, RF-40, RF-41, RF-43) ----------

    @Test
    fun el_telefono_se_limpia_y_tiene_que_ser_solo_digitos_hasta_15() {
        assertEquals("2914550000", limpiarTelefono("291 455-0000"))
        assertEquals("02914550000", limpiarTelefono("(0291) 455 0000"))
        assertEquals("123456789012345", limpiarTelefono("123456789012345"))
        assertNull(limpiarTelefono("291-ABC"))
        assertNull(limpiarTelefono("+54 291"))
        assertNull(limpiarTelefono("1234567890123456"))
        assertNull(limpiarTelefono("  "))
        assertEquals("El teléfono tiene que tener solo números", AVISO_TELEFONO)
    }

    @Test
    fun el_alta_de_un_consultorio_pide_los_tres_campos_y_un_telefono_valido() {
        assertEquals(DatosDeConsultorio("Consultorio Centro", "Calle Inventada 123", "2914550000"), datosDeConsultorio(" Consultorio  Centro ", "Calle Inventada 123", "291 455-0000"))
        assertNull(datosDeConsultorio("", "Calle Inventada 1", "1"))
        assertNull(datosDeConsultorio("X", "  ", "1"))
        assertNull(datosDeConsultorio("X", "Calle Inventada 1", ""))
        assertNull(datosDeConsultorio("X", "Calle Inventada 1", "291-ABC"))
        assertNull(datosDeConsultorio("x".repeat(256), "Calle Inventada 1", "1"))
        assertEquals(AVISO_TELEFONO, avisoDelTelefono("291-ABC"))
        assertNull(avisoDelTelefono(""), "vacío: el botón queda quieto, sin aviso")
        assertNull(avisoDelTelefono("291 455-0000"))
    }

    @Test
    fun un_consultorio_activo_con_el_mismo_nombre_no_se_pide() {
        val elegibles = listOf(con(3, "Dique Inventado 433"), con(5, "Alameda Inventada 104"))
        assertEquals("Dique Inventado 433", duplicadoLocal("  DIQUE INVENTADO 433 ", elegibles)?.nombre)
        assertNull(duplicadoLocal("Rincón Inventado 615", elegibles))
        assertEquals("Ya existe el consultorio «Dique Inventado 433»", avisoConsultorioDuplicadoLocal("Dique Inventado 433"))
    }

    @Test
    fun la_confirmacion_de_desactivar_un_consultorio_dice_secretarias_medicos_y_de_donde_salen() {
        val base = "Los pacientes no van a poder elegir «Dique Inventado 433» para pedir turno y no se va a poder asignar a médicos nuevos. "
        assertEquals(
            base + "Las secretarias vinculadas (2) dejan de verlo. Los médicos que atienden ahí (4) y sus turnos no cambian. (según turnos)",
            textoConfirmacionDesactivarConsultorio("Dique Inventado 433", secretariasTurnos = 2, medicosTurnos = 4, secretariasLocal = 9, medicosLocal = 9),
        )
        assertEquals(
            base + "Las secretarias vinculadas (1) dejan de verlo. Los médicos que atienden ahí (3) y sus turnos no cambian. (según este dispositivo)",
            textoConfirmacionDesactivarConsultorio("Dique Inventado 433", secretariasTurnos = null, medicosTurnos = 4, secretariasLocal = 1, medicosLocal = 3),
        )
    }

    @Test
    fun los_motivos_de_los_consultorios() {
        val crear = AccionDeCatalogo.CREAR
        val cambiar = AccionDeCatalogo.CAMBIAR_ESTADO
        assertEquals("Sin conexión: el consultorio no se creó", motivoDeTurnosConsultorio(e(0, "red"), crear, "X"))
        assertEquals("Sin conexión: no se cambió el consultorio", motivoDeTurnosConsultorio(e(0, "red"), cambiar, "X"))
        assertEquals("Ya existe el consultorio «Dique Inventado 433» en turnos", motivoDeTurnosConsultorio(e(409, "duplicado"), crear, "Dique Inventado 433"))
        assertEquals("El consultorio «Dique Inventado 433» ya no existe en turnos", motivoDeTurnosConsultorio(e(404, "consultorio_no_encontrado"), cambiar, "Dique Inventado 433"))
        assertEquals(
            "«Dique Inventado 433» tiene 3 turnos por delante: no se puede desactivar hasta que no tenga turnos pendientes",
            motivoDeTurnosConsultorio(
                TobbException(409, "con_turnos", "mensaje de turnos", cuerpo = kotlinx.serialization.json.buildJsonObject { put("turnos_por_delante", kotlinx.serialization.json.JsonPrimitive(3)) }),
                cambiar, "Dique Inventado 433",
            ),
        )
        // Sin la cantidad en el cuerpo, el mensaje de turnos.
        assertEquals("«X» tiene 2 turnos por delante: …", motivoDeTurnosConsultorio(e(409, "con_turnos", "«X» tiene 2 turnos por delante: …"), cambiar, "X"))
        assertEquals("Este turnos todavía no permite cambiar consultorios desde la app", motivoDeTurnosConsultorio(e(404, null), cambiar, "X"))
        assertEquals("No se pudo actualizar la lista de turnos: sin conexión", motivoDeTurnosConsultorio(e(0, "red"), AccionDeCatalogo.TRAER_CATALOGO, null))
        assertEquals("Sesión vencida: volvé a iniciar sesión", motivoDeTurnosConsultorio(e(401, "token"), crear, "X"))
        assertEquals("El teléfono tiene que tener solo números (hasta 15).", motivoDeTurnosConsultorio(e(422, "datos_invalidos", "El teléfono tiene que tener solo números (hasta 15)."), crear, "X"))
    }

    @Test
    fun los_avisos_de_alta_de_un_consultorio() {
        assertEquals("Consultorio «Dique Inventado 433» agregado en turnos", avisoConsultorioAgregado("Dique Inventado 433"))
        assertEquals(
            "Se reactivó el consultorio «Dique Inventado 433» en turnos, con la dirección y el teléfono que tenía",
            avisoConsultorioReactivado("Dique Inventado 433"),
        )
    }

    // ---------- T8: selectores por identidad y validación del alta (RF-1, RF-9 a RF-12) ----------

    @Test
    fun el_selector_ofrece_solo_lo_elegible_con_etiquetas_distinguibles_y_elige_por_id() {
        val elegibles = listOf(esp(8, "Odontología"), esp(2, "Pediatría"), esp(5, "Odontología"))
        val opciones = opcionesDelSelector(elegibles)
        assertEquals(listOf("Odontología (2)", "Pediatría", "Odontología (1)"), opciones.map { it.etiqueta }, "en el orden de los elegibles")
        assertEquals(TobbIds.especialidad(5), idDeEtiqueta("Odontología (1)", opciones))
        assertNull(idDeEtiqueta("Odontología", opciones), "el nombre solo no alcanza si está repetido")
        assertNull(idDeEtiqueta(null, opciones))
        val consultorios = opcionesDelSelector(listOf(con(3, "Dique Inventado 433"), con(8, "Dique Inventado 433")))
        assertEquals(listOf("Dique Inventado 433 (1)", "Dique Inventado 433 (2)"), consultorios.map { it.etiqueta })
    }

    @Test
    fun el_valor_mostrado_es_su_etiqueta_o_el_nombre_si_ya_no_es_elegible() {
        val opciones = opcionesDelSelector(listOf(esp(2, "Pediatría")))
        val todas = listOf(esp(2, "Pediatría"), esp(20, "Deportología"))
        assertEquals("Pediatría", valorDelSelector(TobbIds.especialidad(2), opciones, todas.associate { it.id to it.nombre }))
        assertEquals("Deportología (no disponible en turnos)", valorDelSelector(TobbIds.especialidad(20), opciones, todas.associate { it.id to it.nombre }))
        assertNull(valorDelSelector(null, opciones, emptyMap()))
        assertNull(valorDelSelector("e-x", opciones, emptyMap()))
    }

    @Test
    fun el_alta_de_un_medico_se_frena_sin_elegibles_o_con_algo_no_elegible_y_la_de_una_secretaria_no() {
        val especialidades = listOf(esp(2, "Pediatría"))
        val consultorios = listOf(con(3, "Dique Inventado 433"))
        val nombres = mapOf(TobbIds.especialidad(7) to "Odontología", TobbIds.consultorio(4) to "Rincón Inventado 615")
        fun v(rol: Rol, e: String?, c: String?, es: List<EspecialidadTurnos> = especialidades, cs: List<Consultorio> = consultorios) =
            avisoAntesDeCrear(rol, e, c, es, cs, nombres)
        assertNull(v(Rol.MEDICO, TobbIds.especialidad(2), TobbIds.consultorio(3)))
        assertEquals(AVISO_SIN_ESPECIALIDADES, v(Rol.MEDICO, null, null, es = emptyList()))
        assertEquals(AVISO_SIN_CONSULTORIOS, v(Rol.MEDICO, TobbIds.especialidad(2), null, cs = emptyList()))
        assertEquals(avisoEspecialidadNoElegible("Odontología"), v(Rol.MEDICO, TobbIds.especialidad(7), TobbIds.consultorio(3)))
        assertEquals(avisoConsultorioNoElegible("Rincón Inventado 615"), v(Rol.MEDICO, TobbIds.especialidad(2), TobbIds.consultorio(4)))
        assertEquals(avisoEspecialidadNoElegible("e-local-9"), v(Rol.MEDICO, "e-local-9", TobbIds.consultorio(3)), "sin nombre conocido, el id")
        assertNull(v(Rol.SECRETARIA, null, null, es = emptyList(), cs = emptyList()))
        assertNull(v(Rol.ADMIN, null, null, es = emptyList(), cs = emptyList()))
    }

    @Test
    fun cambiar_la_especialidad_o_el_consultorio_de_la_tarjeta_valida_lo_elegido() {
        assertNull(avisoAlCambiarEspecialidad(TobbIds.especialidad(2), listOf(esp(2, "Pediatría")), emptyMap()))
        assertEquals(
            avisoEspecialidadNoElegible("Odontología"),
            avisoAlCambiarEspecialidad(TobbIds.especialidad(7), listOf(esp(2, "Pediatría")), mapOf(TobbIds.especialidad(7) to "Odontología")),
        )
        assertNull(avisoAlCambiarConsultorio(TobbIds.consultorio(3), listOf(con(3, "Dique Inventado 433")), emptyMap()))
        assertEquals(avisoConsultorioNoElegible("X"), avisoAlCambiarConsultorio(TobbIds.consultorio(9), emptyList(), mapOf(TobbIds.consultorio(9) to "X")))
    }
}
