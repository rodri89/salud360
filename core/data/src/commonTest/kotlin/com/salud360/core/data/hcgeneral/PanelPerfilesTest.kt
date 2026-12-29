package com.salud360.core.data.hcgeneral

import com.salud360.core.data.network.hc.HcAsignacionDto
import com.salud360.core.data.network.hc.toModel
import com.salud360.core.data.odontologia.TextosLicenciaOdontologia
import com.salud360.core.model.TobbIds
import com.salud360.core.model.auth.Medico
import com.salud360.core.model.especialidad.AsignacionPerfil
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Reglas del panel de perfiles por historia clínica (spec 106): qué historias clínicas ofrece el selector (RF-20), qué
 * médicos se pueden asignar en cada una (RF-20, RF-26), cómo se lee el perfil de la web según la HC (RF-26) y el aviso
 * del alta con una asignación por HC (RF-26b).
 */
class PanelPerfilesTest {
    private fun medico(n: Long, apellido: String, vararg hc: String) =
        Medico(TobbIds.medico(n), TobbIds.usuario(n), "Prueba", apellido, especialidadesHc = hc.toList())

    // ---- RF-20: selector de historia clínica ----

    @Test
    fun el_selector_muestra_solo_las_hc_configuradas_en_orden_fijo() {
        assertEquals(listOf("clinica", "odontologia"), historiasDelPanel(setOf("odontologia", "pediatria", "clinica")))
        assertEquals(listOf("odontologia"), historiasDelPanel(listOf("odontologia")))
        assertEquals(listOf("clinica"), historiasDelPanel(listOf("clinica", "pediatria")))
        assertEquals(emptyList<String>(), historiasDelPanel(emptyList()))
    }

    @Test
    fun cada_hc_tiene_su_etiqueta() {
        assertEquals("Clínica", etiquetaDeHcDelPanel("clinica"))
        assertEquals("Odontología", etiquetaDeHcDelPanel("odontologia"))
    }

    @Test
    fun cada_hc_valida_con_sus_reglas() {
        assertEquals(ReglasPerfilClinica, reglasDePerfil("clinica"))
        assertEquals(ReglasPerfilOdontologia, reglasDePerfil("odontologia"))
    }

    // ---- RF-20, RF-26: médicos asignables por HC ----

    @Test
    fun los_asignables_de_odontologia_son_los_que_tienen_odontologia_en_turnos() {
        val medicos = listOf(
            medico(1, "Uno", "clinica"),
            medico(2, "Dos", "odontologia"),
            medico(3, "Tres", "clinica", "odontologia"),
            medico(4, "Cuatro", "hepatologia"),
        )
        assertEquals(listOf(2L, 3L), medicosParaAsignar(medicos, emptyList(), "odontologia").map { it.medicoIdTobb })
        // Clínica igual que siempre (hepatología cuenta como clínica), con el parámetro o sin él.
        assertEquals(listOf(1L, 3L, 4L), medicosParaAsignar(medicos, emptyList(), "clinica").map { it.medicoIdTobb })
        assertEquals(listOf(1L, 3L, 4L), medicosParaAsignar(medicos, emptyList()).map { it.medicoIdTobb })
    }

    @Test
    fun el_mismo_medico_tiene_un_perfil_por_hc() {
        // Caso límite: clínica y odontología, cada una con sus asignaciones (de su propia API).
        val medicos = listOf(medico(3, "Tres", "clinica", "odontologia"))
        val deClinica = listOf(AsignacionPerfil(3, "Tres, Prueba", vinculado = true, activo = true, perfilId = 7, perfilWeb = 2))
        val deOdontologia = listOf(AsignacionPerfil(3, vinculado = false, perfilId = 1))
        assertEquals(7L, medicosParaAsignar(medicos, deClinica, "clinica").single().perfilId)
        val odo = medicosParaAsignar(medicos, deOdontologia, "odontologia").single()
        assertEquals(1L, odo.perfilId)
        assertEquals(false, odo.vinculado)
    }

    @Test
    fun el_asignable_lleva_el_perfil_de_la_web_y_el_motivo() {
        val medicos = listOf(medico(2, "Dos", "odontologia"), medico(3, "Tres", "odontologia"))
        val asignaciones = listOf(
            AsignacionPerfil(2, "Dos, Prueba", vinculado = true, activo = true, perfilId = 1, perfilWeb = 2),
            AsignacionPerfil(3, vinculado = false, motivo = "medico_duplicado"),
        )
        val (dos, tres) = medicosParaAsignar(medicos, asignaciones, "odontologia")
        assertEquals(2, dos.perfilWeb)
        assertEquals(null, dos.motivo)
        assertEquals(null, tres.perfilWeb)
        assertEquals("medico_duplicado", tres.motivo)
    }

    @Test
    fun la_api_manda_el_motivo_de_un_numero_repetido() {
        val json = """{"medico_id_tobb": 3, "vinculado": false, "perfil_id": null, "perfil_web": null, "motivo": "medico_duplicado"}"""
        val a = Json.decodeFromString(HcAsignacionDto.serializer(), json).toModel()
        assertEquals(AsignacionPerfil(3, vinculado = false, motivo = "medico_duplicado"), a)
        // Clínica no lo manda: queda null, como siempre.
        assertEquals(null, Json.decodeFromString(HcAsignacionDto.serializer(), """{"medico_id_tobb": 3, "vinculado": true}""").toModel().motivo)
    }

    @Test
    fun el_no_vinculado_se_explica_segun_la_hc() {
        // Clínica: el texto de siempre (RNF-3).
        assertEquals("Todavía sin usuario en la historia clínica general", textoNoVinculado("clinica", null))
        // Odontología: RF-27 y, vinculado dos veces, el motivo de la 102 (caso límite de RF-47).
        assertEquals("No vinculado en la web", textoNoVinculado("odontologia", null))
        assertEquals(TextosLicenciaOdontologia.DUPLICADO, textoNoVinculado("odontologia", "medico_duplicado"))
    }

    // ---- RF-18, RF-20, RF-26: qué HC muestra cada parte del panel ----

    @Test
    fun el_selector_sin_ninguna_hc_configurada_queda_con_clinica_como_hoy() {
        // Sin URL de clínica ni de odontología, la solapa es la de siempre (clínica, sin conexión).
        assertEquals(listOf("clinica"), historiasDelSelector(emptyList()))
        assertEquals(listOf("odontologia"), historiasDelSelector(listOf("odontologia")))
        assertEquals(listOf("clinica", "odontologia"), historiasDelSelector(listOf("odontologia", "clinica")))
    }

    @Test
    fun el_alta_y_la_ficha_tienen_un_selector_por_cada_hc_con_perfiles_del_medico() {
        assertEquals(listOf("clinica", "odontologia"), historiasConPerfilDelMedico(listOf("odontologia", "pediatria", "clinica")))
        assertEquals(listOf("odontologia"), historiasConPerfilDelMedico(setOf("odontologia")))
        assertEquals(emptyList<String>(), historiasConPerfilDelMedico(listOf("pediatria")))
        assertEquals(listOf("clinica", "odontologia"), historiasConPerfiles)
    }

    @Test
    fun cada_hc_se_nombra_en_los_mensajes() {
        // Clínica igual que siempre («Sin conexión con la historia clínica general…»).
        assertEquals("historia clínica general", nombreDeHcEnMensajes("clinica"))
        assertEquals("historia clínica de odontología", nombreDeHcEnMensajes("odontologia"))
    }

    @Test
    fun el_perfil_de_la_web_se_muestra_en_el_panel_solo_en_odontologia() {
        // Clínica no lo mostraba en el panel y no cambia (RNF-3); odontología sí (RF-26).
        assertEquals(null, perfilWebEnElPanel("clinica", 2))
        assertEquals("Perfil en la web: Ortodoncia", perfilWebEnElPanel("odontologia", 1))
        assertEquals(null, perfilWebEnElPanel("odontologia", null))
    }

    // ---- RF-26: perfil de la web según la HC ----

    @Test
    fun perfil_de_la_web_en_odontologia() {
        assertEquals("Perfil en la web: Ortodoncia", textoPerfilWeb("odontologia", 1))
        assertEquals("Perfil en la web: Odontología general", textoPerfilWeb("odontologia", 2))
        assertEquals("Perfil en la web: otro", textoPerfilWeb("odontologia", 3))
        assertEquals("Perfil en la web: otro", textoPerfilWeb("odontologia", 0))
    }

    @Test
    fun perfil_de_la_web_en_clinica() {
        // Spec 001 RF-32: 2 → Hepatología; 1, 5 y 9 → Clínica general.
        assertEquals("Perfil en la web: Hepatología", textoPerfilWeb("clinica", 2))
        assertEquals("Perfil en la web: Clínica general", textoPerfilWeb("clinica", 1))
        assertEquals("Perfil en la web: Clínica general", textoPerfilWeb("clinica", 5))
        assertEquals("Perfil en la web: Clínica general", textoPerfilWeb("clinica", 9))
        assertEquals("Perfil en la web: otro", textoPerfilWeb("clinica", 3))
    }

    @Test
    fun sin_perfil_de_la_web_no_hay_texto() {
        // No vinculado (la API no lo informa) o una HC sin perfiles.
        assertEquals(null, textoPerfilWeb("odontologia", null))
        assertEquals(null, textoPerfilWeb("clinica", null))
        assertEquals(null, textoPerfilWeb("pediatria", 1))
    }

    // ---- RF-26b: aviso del alta ----

    private val email = "medica@ejemplo.test"

    @Test
    fun sin_perfiles_pedidos_solo_dice_creado() {
        assertEquals(AvisoDeAlta("Usuario $email creado", esError = false), avisoDeAlta(email, emptyMap()))
    }

    @Test
    fun clinica_sola_dice_lo_mismo_que_antes() {
        // RNF-3: los textos del alta de clínica no cambian.
        assertEquals(
            AvisoDeAlta("Usuario $email creado, con su perfil de la historia clínica general", esError = false),
            avisoDeAlta(email, mapOf("clinica" to AsignacionDelAlta.Asignada)),
        )
        assertEquals(
            AvisoDeAlta("Usuario $email creado; falta asignarle el perfil: sin conexión", esError = true),
            avisoDeAlta(email, mapOf("clinica" to AsignacionDelAlta.Fallida("sin conexión"))),
        )
        assertEquals(
            AvisoDeAlta("Usuario $email creado; falta asignarle el perfil: turnos no devolvió su número de médico", esError = true),
            avisoDeAlta(email, mapOf("clinica" to AsignacionDelAlta.Fallida("turnos no devolvió su número de médico"))),
        )
    }

    @Test
    fun odontologia_sola() {
        assertEquals(
            AvisoDeAlta("Usuario $email creado, con su perfil de odontología", esError = false),
            avisoDeAlta(email, mapOf("odontologia" to AsignacionDelAlta.Asignada)),
        )
        assertEquals(
            AvisoDeAlta(
                "Usuario $email creado; no se pudo asignar el perfil de Odontología: sin conexión. Asignalo en Perfiles HC",
                esError = true,
            ),
            avisoDeAlta(email, mapOf("odontologia" to AsignacionDelAlta.Fallida("sin conexión"))),
        )
    }

    @Test
    fun las_dos_asignadas() {
        assertEquals(
            AvisoDeAlta("Usuario $email creado, con sus perfiles de la historia clínica general y de odontología", esError = false),
            avisoDeAlta(email, mapOf("odontologia" to AsignacionDelAlta.Asignada, "clinica" to AsignacionDelAlta.Asignada)),
        )
    }

    @Test
    fun una_de_las_dos_falla() {
        assertEquals(
            AvisoDeAlta(
                "Usuario $email creado; no se pudo asignar el perfil de Odontología: La web no respondió. Asignalo en Perfiles HC",
                esError = true,
            ),
            avisoDeAlta(
                email,
                mapOf("clinica" to AsignacionDelAlta.Asignada, "odontologia" to AsignacionDelAlta.Fallida("La web no respondió")),
            ),
        )
        assertEquals(
            AvisoDeAlta(
                "Usuario $email creado; no se pudo asignar el perfil de Clínica: sin conexión. Asignalo en Perfiles HC",
                esError = true,
            ),
            avisoDeAlta(
                email,
                mapOf("clinica" to AsignacionDelAlta.Fallida("sin conexión"), "odontologia" to AsignacionDelAlta.Asignada),
            ),
        )
    }

    @Test
    fun fallan_las_dos_y_se_nombran_las_dos_en_orden_fijo() {
        assertEquals(
            AvisoDeAlta(
                "Usuario $email creado; no se pudo asignar el perfil de Clínica: sin conexión; no se pudo asignar el perfil de " +
                    "Odontología: Perfil inexistente. Asignalos en Perfiles HC",
                esError = true,
            ),
            avisoDeAlta(
                email,
                mapOf(
                    "odontologia" to AsignacionDelAlta.Fallida("Perfil inexistente"),
                    "clinica" to AsignacionDelAlta.Fallida("sin conexión"),
                ),
            ),
        )
    }
}
