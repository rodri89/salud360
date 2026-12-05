package com.salud360.core.data.turnos

import com.salud360.core.model.turnos.EstadoTurno
import com.salud360.core.model.turnos.Turno
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** La confirmación del turno por WhatsApp: número argentino, texto, URL `wa.me` y cuándo se ofrece. Datos inventados. */
class ConfirmacionWhatsAppTest {

    // ---------- Número ----------

    @Test
    fun numeros_argentinos_con_y_sin_codigo_de_pais() {
        assertEquals("5492915123456", numeroParaWhatsApp("0291-155123456"), "0 de característica y 15 de celular")
        assertEquals("5492914123456", numeroParaWhatsApp("2914123456"))
        assertEquals("5492914123456", numeroParaWhatsApp("+54 9 291 412 3456"))
        assertEquals("5492914123456", numeroParaWhatsApp("54 291 4123456"), "sin el 9 se agrega")
        assertEquals("5491112345678", numeroParaWhatsApp("(011) 15 1234-5678"))
        assertEquals("5492954123456", numeroParaWhatsApp("02954 15 123456"), "característica de 4 dígitos")
        assertEquals("5492914123456", numeroParaWhatsApp("0054 9 291 4123456"))
    }

    @Test
    fun numeros_que_no_sirven() {
        assertNull(numeroParaWhatsApp(""))
        assertNull(numeroParaWhatsApp("   "))
        assertNull(numeroParaWhatsApp("no tiene"), "letras")
        assertNull(numeroParaWhatsApp("291412345a"), "con letras")
        assertNull(numeroParaWhatsApp("4123456"), "sin característica")
        assertNull(numeroParaWhatsApp("29141234567890"), "demasiado largo")
    }

    // ---------- Texto ----------

    private val completo = DatosConfirmacionTurno(
        paciente = "PRUEBA, Ana", medicoNombre = "Juana", medicoApellido = "Ejemplo", medicoSexo = "F", especialidad = "Odontología",
        consultorio = "Consultorio Centro", direccion = "Calle Falsa 123", fecha = LocalDate(2026, 12, 9), hora = LocalTime(9, 5),
        telefono = "2914123456",
    )

    @Test
    fun el_texto_con_todos_los_datos_uno_abajo_del_otro() {
        assertEquals(
            """
            Hola Ana, te confirmamos tu turno con Dra. Juana Ejemplo (Odontología).
            Día: 09/12/2026
            Hora: 09:05
            Consultorio: Consultorio Centro
            Dirección: Calle Falsa 123
            Por favor avisanos si no podés asistir.
            """.trimIndent(),
            textoConfirmacionTurno(completo),
        )
        assertTrue(textoConfirmacionTurno(completo.copy(medicoSexo = "M")).contains("con Dr. Juana Ejemplo ("))
    }

    @Test
    fun lo_que_falta_se_omite_sin_huecos_ni_null() {
        val t = textoConfirmacionTurno(completo.copy(paciente = "Ana", medicoSexo = "", especialidad = " ", consultorio = "", direccion = ""))
        assertEquals(
            """
            Hola Ana, te confirmamos tu turno con Juana Ejemplo.
            Día: 09/12/2026
            Hora: 09:05
            Por favor avisanos si no podés asistir.
            """.trimIndent(),
            t,
        )
        assertFalse(t.contains("null"))
        assertTrue(textoConfirmacionTurno(completo.copy(paciente = "")).startsWith("Hola, te confirmamos"))
    }

    // ---------- URL ----------

    @Test
    fun la_url_de_wa_me_con_el_texto_codificado() {
        assertEquals("https://wa.me/5492914123456?text=Hola%20Ana%2C%20d%C3%ADa%0AHora%3A%2009%3A05%20%26%20m%C3%A1s", urlWhatsApp("5492914123456", "Hola Ana, día\nHora: 09:05 & más"))
        val c = assertIs<ConfirmacionWhatsApp.Lista>(confirmacionWhatsApp(completo))
        assertTrue(c.url.startsWith("https://wa.me/5492914123456?text=Hola%20Ana%2C%20te%20confirmamos"))
        assertEquals(ConfirmacionWhatsApp.SinTelefono(MOTIVO_SIN_TELEFONO_VALIDO), confirmacionWhatsApp(completo.copy(telefono = "")))
        assertEquals("El paciente no tiene un teléfono válido", MOTIVO_SIN_TELEFONO_VALIDO)
    }

    // ---------- Cuándo se ofrece ----------

    @Test
    fun solo_turnos_de_hoy_en_adelante_con_paciente_y_no_cancelados() {
        val hoy = LocalDate(2026, 12, 5)
        val t = Turno("t1", "p1", "m1", "c1", hoy, LocalTime(9, 0))
        assertTrue(ofreceConfirmacionWhatsApp(t, hoy))
        assertTrue(ofreceConfirmacionWhatsApp(t.copy(fecha = LocalDate(2026, 12, 9)), hoy))
        assertFalse(ofreceConfirmacionWhatsApp(t.copy(fecha = LocalDate(2026, 12, 4)), hoy), "pasado")
        assertFalse(ofreceConfirmacionWhatsApp(t.copy(pacienteId = null), hoy), "sin paciente")
        assertFalse(ofreceConfirmacionWhatsApp(t.copy(estado = EstadoTurno.CANCELADO), hoy))
        assertFalse(ofreceConfirmacionWhatsApp(t.copy(estado = EstadoTurno.BLOQUEADO), hoy))
    }
}
