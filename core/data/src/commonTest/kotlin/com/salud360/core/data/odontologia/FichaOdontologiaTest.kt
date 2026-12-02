package com.salud360.core.data.odontologia

import com.salud360.core.data.network.TobbException
import com.salud360.core.data.network.hc.HcPacienteFicha
import com.salud360.core.data.repos.PacientesHcRepository
import com.salud360.core.model.hc.Consulta
import com.salud360.core.model.hc.EstadoConsulta
import com.salud360.core.model.pacientes.PacienteExtra
import com.salud360.core.model.pacientes.Paciente
import com.salud360.core.model.pacientes.Sexo
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * La ficha del paciente nuevo desde la app (spec 104, T23c, RF-70 a RF-79): qué hace «Nueva consulta» según el vínculo, los
 * datos que se mandan, la ficha primera en la cola y lo que espera de ella, rechazos y descarte, y la fecha `1000-01-01` de la
 * web como vacía. Todo puro.
 */
class FichaOdontologiaTest {
    private val sinFicha = VinculoPorDni.SinVincular(MotivoSinVinculo.SIN_FICHA, "No hay una ficha…")

    // ---------- Qué hace «Nueva consulta» (RF-70, RF-72, RF-74, RF-79) ----------

    @Test
    fun nueva_consulta_crea_la_ficha_solo_sin_ficha_o_si_la_ficha_salio_de_la_cartera() {
        assertEquals(QueHaceNuevaConsulta.CONSULTA, queHaceNuevaConsulta(VinculoPorDni.Vinculado(7), escribeAlguna = true))
        assertEquals(QueHaceNuevaConsulta.FICHA_Y_CONSULTA, queHaceNuevaConsulta(sinFicha, escribeAlguna = true))
        assertEquals(
            QueHaceNuevaConsulta.FICHA_Y_CONSULTA,
            queHaceNuevaConsulta(VinculoPorDni.SinVincular(MotivoSinVinculo.YA_NO_VINCULADO, "x"), escribeAlguna = true),
        )
        assertEquals(QueHaceNuevaConsulta.VISTA, queHaceNuevaConsulta(VinculoPorDni.SinVincular(MotivoSinVinculo.DOCUMENTO_INVALIDO, "x"), true))
        assertEquals(QueHaceNuevaConsulta.VISTA, queHaceNuevaConsulta(VinculoPorDni.SinVincular(MotivoSinVinculo.VARIAS_FICHAS, "x"), true))
        assertEquals(
            QueHaceNuevaConsulta.FICHA_Y_CONSULTA, queHaceNuevaConsulta(VinculoPorDni.NoSePudo(TobbException(0, "red", "x")), true),
            "sin señal: la ficha sale primera al volver y la web decide (RF-77)",
        )
        for (v in listOf(VinculoPorDni.Vinculado(7), sinFicha)) {
            assertEquals(QueHaceNuevaConsulta.VISTA, queHaceNuevaConsulta(v, escribeAlguna = false), "sin secciones, la 102")
        }
    }

    @Test
    fun la_ficha_lleva_los_datos_del_paciente_en_la_app() {
        val p = Paciente(
            id = "p1", dni = "30.111.222", nombre = " Ana ", apellido = "Pérez", sexo = Sexo.F, fechaNacimiento = LocalDate(1990, 5, 10),
            telefono = "291", mail = "a@b.invalid", domicilio = "Calle 1", localidad = "Bahía", obraSocial = "OS", numeroAfiliado = "N1",
            obraSocialPlan = "P1",
        )
        assertEquals(
            mapOf(
                "dni" to "30111222", "nombre" to "Ana", "apellido" to "Pérez", "fecha_nacimiento" to "1990-05-10", "sexo" to "F",
                "telefono" to "291", "mail" to "a@b.invalid", "domicilio" to "Calle 1", "localidad" to "Bahía", "obra_social" to "OS",
                "numero_afiliado" to "N1", "obra_social_plan" to "P1",
            ),
            fichaParaEnviar(p),
        )
        val sinDatos = fichaParaEnviar(Paciente(id = "p2", dni = "30111223", nombre = "Juan", apellido = "Gómez", sexo = Sexo.X))
        assertEquals("", sinDatos["fecha_nacimiento"])
        assertEquals("", sinDatos["sexo"], "la web solo tiene M y F")
    }

    // ---------- La ficha primera y lo que espera de ella (RF-77) ----------

    private fun e(clave: String, accion: AccionOdontologia, dato: String, orden: Long, consulta: String? = null, datos: Map<String, String> = emptyMap(), estado: EstadoEnvioOdontologia = EstadoEnvioOdontologia.Pendiente) =
        EnvioOdontologia(clave, accion, "p1", dato, consulta, datos, orden, estado)

    private fun cadena(estadoFicha: EstadoEnvioOdontologia) = listOf(
        e("k0", AccionOdontologia.FICHA, "p1", 1, estado = estadoFicha),
        e("k1", AccionOdontologia.CONSULTA_ALTA, "odp-c1", 2, datos = mapOf(DATO_FICHA to "k0")),
        e("k2", AccionOdontologia.ALERTA, IdsFichaPendiente.alerta("p1"), 3, consulta = "odp-c1"),
    )

    @Test
    fun la_ficha_sale_primera_y_despues_la_consulta_y_lo_cargado() {
        assertEquals(listOf("k0", "k1", "k2"), planDeEnvio(cadena(EstadoEnvioOdontologia.Pendiente)).aEnviar.map { it.clave })
    }

    @Test
    fun mientras_la_ficha_espera_la_consulta_y_lo_cargado_esperan_con_su_motivo() {
        val plan = planDeEnvio(cadena(EstadoEnvioOdontologia.EnEspera("licencia", porPermiso = true)))
        assertTrue(plan.aEnviar.isEmpty())
        val espera = EstadoEnvioOdontologia.EnEspera(MOTIVO_FALTA_LA_FICHA, porPermiso = false)
        assertEquals(mapOf("k1" to espera, "k2" to espera), plan.bloqueados)
        assertEquals("En espera: falta crear la ficha en la web", textoDelEstado(espera))
    }

    @Test
    fun con_la_ficha_rechazada_o_descartada_lo_que_espera_no_se_puede_enviar() {
        for (estado in listOf(EstadoEnvioOdontologia.Rechazado("hay más de una ficha"), EstadoEnvioOdontologia.Descartado)) {
            val plan = planDeEnvio(cadena(estado))
            val rechazo = EstadoEnvioOdontologia.Rechazado(MOTIVO_FICHA_NO_CREADA)
            assertEquals(mapOf("k1" to rechazo, "k2" to rechazo), plan.bloqueados, "$estado")
        }
        assertEquals("No se pudo enviar: la ficha no se creó en la web", textoDelEstado(EstadoEnvioOdontologia.Rechazado(MOTIVO_FICHA_NO_CREADA)))
    }

    @Test
    fun una_consulta_que_no_depende_de_una_ficha_sigue_como_siempre() {
        val envios = listOf(e("k1", AccionOdontologia.CONSULTA_ALTA, "odp-c1", 1), e("k2", AccionOdontologia.ALERTA, "odw-alerta-7", 2, consulta = "odp-c1"))
        assertEquals(listOf("k1", "k2"), planDeEnvio(envios).aEnviar.map { it.clave })
    }

    @Test
    fun los_rechazos_de_la_ficha_son_rechazos_y_ocupado_es_transitorio() {
        assertEquals(
            EstadoEnvioOdontologia.Rechazado("hay más de una ficha de odontología con el DNI 30111222 en la web: avisale al administrador de la web"),
            clasificarErrorOdontologia(TobbException(409, "paciente_ambiguo", "hay más de una ficha de odontología con el DNI 30111222 en la web: avisale al administrador de la web")),
        )
        assertEquals(EstadoEnvioOdontologia.Rechazado("DNI malo"), clasificarErrorOdontologia(TobbException(422, "dni_invalido", "DNI malo")))
        assertEquals(EstadoEnvioOdontologia.EnEspera(MOTIVO_SERVIDOR, porPermiso = false), clasificarErrorOdontologia(TobbException(503, "ocupado", "x")))
    }

    @Test
    fun reintentar_o_descartar_lo_que_esperaba_la_ficha_va_a_toda_la_cadena() {
        val rechazo = EstadoEnvioOdontologia.Rechazado(MOTIVO_FICHA_NO_CREADA)
        val envios = listOf(
            e("k0", AccionOdontologia.FICHA, "p1", 1, estado = EstadoEnvioOdontologia.Rechazado("ambigua")),
            e("k1", AccionOdontologia.CONSULTA_ALTA, "odp-c1", 2, datos = mapOf(DATO_FICHA to "k0"), estado = rechazo),
            e("k2", AccionOdontologia.ALERTA, IdsFichaPendiente.alerta("p1"), 3, consulta = "odp-c1", estado = rechazo),
            e("k3", AccionOdontologia.PLAN_ALTA, "odp-p1", 4, consulta = "odp-c1", estado = rechazo),
        )
        assertEquals(listOf("k0", "k1", "k2"), clavesDeLaAccion(IdsFichaPendiente.alerta("p1"), envios, AccionDeEnvio.REINTENTAR))
        assertEquals(listOf("k0", "k1", "k2", "k3"), clavesDeLaAccion(IdsFichaPendiente.alerta("p1"), envios, AccionDeEnvio.DESCARTAR), "descartar la ficha descarta todo lo que esperaba de ella")
    }

    // ---------- La ficha en la cola y el aviso de la HC (RF-76, RF-79) ----------

    @Test
    fun la_ficha_vigente_es_la_que_no_se_descarto_y_el_aviso_dice_como_va() {
        assertNull(fichaVigente(listOf(e("k0", AccionOdontologia.FICHA, "p1", 1, estado = EstadoEnvioOdontologia.Descartado))))
        val pendiente = e("k0", AccionOdontologia.FICHA, "p1", 1)
        assertEquals(pendiente, fichaVigente(listOf(pendiente)))
        assertEquals("La ficha de odontología se crea en la web al enviar la primera consulta", avisoDeLaFicha(pendiente))
        assertEquals(
            "No se pudo crear la ficha de odontología en la web: hay más de una ficha",
            avisoDeLaFicha(pendiente.copy(estado = EstadoEnvioOdontologia.Rechazado("hay más de una ficha"))),
        )
    }

    @Test
    fun la_consulta_creada_mientras_se_crea_la_ficha_se_lista_con_falta_enviar() {
        val consultas = listOf(Consulta("odp-cabc", "p1", "m1", "odontologia", "odo_general", LocalDate(2026, 11, 30), EstadoConsulta.CERRADA))
        assertTrue(listaDeConsultasDeOdontologia(consultas, "m1", emptyList()).isEmpty(), "sin vínculo ni ficha en camino, ninguna (102)")
        val extras = listOf(filaDeEnvio(e("k0", AccionOdontologia.FICHA, "p1", 1)))
        assertEquals(listOf(listOf(TEXTO_FALTA_ENVIAR_CONSULTA)), listaDeConsultasDeOdontologia(consultas, "m1", extras).map { it.etiquetas })
        val descartada = listOf(filaDeEnvio(e("k0", AccionOdontologia.FICHA, "p1", 1, estado = EstadoEnvioOdontologia.Descartado)))
        assertTrue(listaDeConsultasDeOdontologia(consultas, "m1", descartada).isEmpty())
        assertEquals(PacienteExtra("p1", "odontologia", PREFIJO_COLA_ODONTOLOGIA + "k0", extras.single().valor), extras.single())
        assertTrue(PacientesHcRepository.EXTRA_HC_PACIENTE_ID !in extras.map { it.clave })
    }

    // ---------- La fecha vacía de la web (1000-01-01) ----------

    @Test
    fun la_fecha_de_nacimiento_vacia_de_la_web_no_completa_la_del_paciente() {
        val p = Paciente(id = "p1", dni = "30111222", nombre = "Ana", apellido = "Pérez")
        for (vacia in listOf("1000-01-01", "1000-01-01 00:00:00", "0000-00-00")) {
            assertNull(completarConFicha(p, HcPacienteFicha(id = 7, dni = "30111222", fechaNacimiento = vacia)).fechaNacimiento, vacia)
        }
        assertEquals(LocalDate(1990, 5, 10), completarConFicha(p, HcPacienteFicha(id = 7, dni = "30111222", fechaNacimiento = "1990-05-10")).fechaNacimiento)
        val conFecha = p.copy(fechaNacimiento = LocalDate(1985, 1, 2))
        assertEquals(LocalDate(1985, 1, 2), completarConFicha(conFecha, HcPacienteFicha(id = 7, dni = "30111222", fechaNacimiento = "1990-05-10")).fechaNacimiento, "nunca pisa la de turnos")
    }

    // ---------- Completar la ficha que ya está en la cartera (T23d, RF-75, RF-75b) ----------

    @Test
    fun la_primera_nueva_consulta_de_un_paciente_vinculado_completa_su_ficha_una_sola_vez() {
        assertTrue(completarFichaAntes(vinculado = true, marcada = false, envios = emptyList()))
        assertEquals(false, completarFichaAntes(vinculado = true, marcada = true, envios = emptyList()), "ya se completó (o se descartó) en este dispositivo")
        assertEquals(false, completarFichaAntes(vinculado = false, marcada = false, envios = emptyList()), "sin vínculo, la ficha se crea (RF-70)")
        val enCola = e("k0", AccionOdontologia.COMPLETAR_FICHA, "p1", 1)
        assertEquals(false, completarFichaAntes(true, false, listOf(enCola)), "ya hay uno en la cola")
        assertTrue(completarFichaAntes(true, false, listOf(enCola.copy(estado = EstadoEnvioOdontologia.Descartado))))
    }

    @Test
    fun la_consulta_no_espera_al_completado_de_la_ficha() {
        val consulta = e("k1", AccionOdontologia.CONSULTA_ALTA, "odp-c1", 2)
        val alerta = e("k2", AccionOdontologia.ALERTA, "odw-alerta-7", 3, consulta = "odp-c1")
        val completar = e("k0", AccionOdontologia.COMPLETAR_FICHA, "p1", 1)
        assertEquals(listOf("k0", "k1", "k2"), planDeEnvio(listOf(completar, consulta, alerta)).aEnviar.map { it.clave }, "sale primero")
        val rechazado = completar.copy(estado = EstadoEnvioOdontologia.Rechazado("x"))
        val plan = planDeEnvio(listOf(rechazado, consulta, alerta))
        assertEquals(listOf("k1", "k2"), plan.aEnviar.map { it.clave })
        assertTrue(plan.bloqueados.isEmpty())
        val enEspera = completar.copy(estado = EstadoEnvioOdontologia.EnEspera("licencia", porPermiso = true))
        assertEquals(listOf("k1", "k2"), planDeEnvio(listOf(enEspera, consulta, alerta)).aEnviar.map { it.clave })
    }
}
