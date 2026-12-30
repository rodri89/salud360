package com.salud360.core.data.consultorio

import com.salud360.core.data.admin.datosDeConsultorio
import com.salud360.core.model.TobbIds
import com.salud360.core.model.turnos.Consultorio
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 010, cambio del 2026-12-28 (T15; RF-57, RF-57b, RF-61b, RF-66b, «Datos normalizados del consultorio», «Sin
 * teléfono»): los datos del consultorio como los compara y los manda la app, iguales a `ConsultoriosReglas::validarEdicion` y
 * `::mismosDatos` de turnos. Datos inventados.
 */
class DatosDelConsultorioTest {
    private val deTurnos = Consultorio(TobbIds.consultorio(3), "Dique Inventado 433", "Bulevar Inventado 505", "2914550000")

    // ---------- Datos normalizados ----------

    @Test
    fun recorta_nombre_y_direccion_y_el_telefono_queda_como_lo_guarda_turnos() {
        assertEquals(
            DatosNormalizados("Dique Inventado 433", "Bulevar Inventado 505", "2914550000"),
            normalizarDatos("  Dique   Inventado 433 ", " Bulevar Inventado 505  ", "0291 455-0000"),
        )
        assertEquals("2914550000", normalizarDatos("X", "Y", "(0291) 455-0000").telefono)
        assertEquals("2914550000", normalizarDatos("X", "Y", "2914550000").telefono)
    }

    @Test
    fun telefono_vacio_o_ceros_es_cero() {
        for (t in listOf("", "   ", "0", "000", "0-0")) assertEquals("0", normalizarDatos("X", "Y", t).telefono, "«$t»")
    }

    @Test
    fun mismos_datos_no_cuenta_recortar_ni_el_cero_inicial() {
        assertTrue(mismosDatos(normalizarDatos(" Dique Inventado 433 ", "Bulevar Inventado 505 ", "0291 455-0000"), deTurnos))
        assertTrue(mismosDatos(normalizarDatos("Dique  Inventado  433", "Bulevar Inventado 505", "2914550000"), deTurnos), "como turnos, los espacios de más del medio tampoco")
        assertFalse(mismosDatos(normalizarDatos("Dique inventado 433", "Bulevar Inventado 505", "2914550000"), deTurnos), "las mayúsculas sí cuentan")
        assertFalse(mismosDatos(normalizarDatos("Dique Inventado 433", "Otra 1", "2914550000"), deTurnos))
        assertFalse(mismosDatos(normalizarDatos("Dique Inventado 433", "Bulevar Inventado 505", ""), deTurnos))
        val sinTelefono = deTurnos.copy(telefono = "0")
        assertTrue(mismosDatos(normalizarDatos("Dique Inventado 433", "Bulevar Inventado 505", ""), sinTelefono), "vacío = 0")
        assertTrue(mismosDatos(normalizarDatos("Dique Inventado 433", "Bulevar Inventado 505", ""), deTurnos.copy(telefono = "")), "una copia vieja sin teléfono")
    }

    // ---------- Validación al editar (RF-57) ----------

    @Test
    fun al_editar_el_telefono_vacio_es_valido_y_en_el_alta_no() {
        val r = validarDatosAlEditar("Dique Inventado 433", "Bulevar Inventado 505", "")
        assertEquals(DatosNormalizados("Dique Inventado 433", "Bulevar Inventado 505", "0"), r.datos)
        assertTrue(r.errores.isEmpty())
        assertNull(datosDeConsultorio("Dique Inventado 433", "Bulevar Inventado 505", ""), "en el alta de la 007 sigue siendo obligatorio")
    }

    @Test
    fun al_editar_los_datos_invalidos_dicen_el_campo() {
        assertEquals(mapOf(CampoDeDatos.NOMBRE to "Falta el nombre del consultorio"), validarDatosAlEditar("  ", "Y", "1").errores)
        assertEquals(mapOf(CampoDeDatos.DIRECCION to "Falta la dirección del consultorio"), validarDatosAlEditar("X", "", "1").errores)
        assertEquals(
            mapOf(CampoDeDatos.NOMBRE to "El nombre puede tener hasta 255 caracteres", CampoDeDatos.DIRECCION to "La dirección puede tener hasta 255 caracteres"),
            validarDatosAlEditar("n".repeat(256), "d".repeat(256), "").errores,
        )
        assertEquals(mapOf(CampoDeDatos.TELEFONO to "El teléfono tiene que tener solo números"), validarDatosAlEditar("X", "Y", "291-ABC").errores)
        assertEquals(mapOf(CampoDeDatos.TELEFONO to "El teléfono tiene que tener solo números"), validarDatosAlEditar("X", "Y", "1234567890123456").errores, "hasta 15 dígitos")
        assertNull(validarDatosAlEditar("X", "Y", "291-ABC").datos, "con errores no hay qué mandar")
        assertTrue(validarDatosAlEditar("n".repeat(255), "d".repeat(255), "123456789012345").errores.isEmpty())
    }

    // ---------- Sin teléfono ----------

    @Test
    fun el_cero_se_muestra_vacio_y_en_el_listado_sin_telefono() {
        assertEquals("", telefonoParaMostrar("0"))
        assertEquals("", telefonoParaMostrar(""))
        assertEquals("2914550000", telefonoParaMostrar("2914550000"))
        assertEquals("Sin teléfono", telefonoDelListado("0"))
        assertEquals("Sin teléfono", telefonoDelListado(" "))
        assertEquals("2914550000", telefonoDelListado("2914550000"))
    }

    // ---------- Leyendas (RF-61b) ----------

    @Test
    fun leyendas_de_nombre_o_direccion_cambiados_y_de_telefono_vacio() {
        val cambioDeNombre = "Cambiar el nombre o la dirección cambia cómo aparece el consultorio en la web de turnos (su página «consultorio=…») y en los recordatorios de turnos"
        val sinTelefono = "Sin teléfono: turnos lo guarda como 0 y así lo van a ver sus recordatorios"
        assertEquals(emptyList(), leyendasDeDatos(" Dique Inventado 433 ", "Bulevar Inventado 505", "0291 455-0000", deTurnos), "recortar no cuenta")
        assertEquals(listOf(cambioDeNombre), leyendasDeDatos("Dique Nuevo", "Bulevar Inventado 505", "2914550000", deTurnos))
        assertEquals(listOf(cambioDeNombre), leyendasDeDatos("Dique Inventado 433", "Otra dirección", "2914550000", deTurnos))
        assertEquals(listOf(sinTelefono), leyendasDeDatos("Dique Inventado 433", "Bulevar Inventado 505", "", deTurnos))
        assertEquals(listOf(cambioDeNombre, sinTelefono), leyendasDeDatos("Otro", "Bulevar Inventado 505", "  ", deTurnos))
    }

    // ---------- Aviso de reactivación en el alta (RF-66b) ----------

    @Test
    fun aviso_de_reactivacion_solo_contra_un_inactivo_con_el_mismo_nombre() {
        val inactivo = Consultorio(TobbIds.consultorio(4), "Rincón Inventado 615", activo = false)
        val activo = Consultorio(TobbIds.consultorio(5), "Alameda Inventada", activo = true)
        val lista = listOf(inactivo, activo, Consultorio(TobbIds.consultorio(6), "", activo = false))
        val aviso = "Ya hay un consultorio inactivo con ese nombre: al agregar se reactiva con su dirección y su teléfono, y se le aplican el ícono y los colores elegidos."
        assertEquals(aviso, avisoDeReactivacionPrevia("  rincon  INVENTADO 615 ", lista), "con la normalización de la 007")
        assertNull(avisoDeReactivacionPrevia("Alameda Inventada", lista), "contra un activo es el duplicado de la 007, no este aviso")
        assertNull(avisoDeReactivacionPrevia("Otro", lista))
        assertNull(avisoDeReactivacionPrevia("  ", lista), "un nombre vacío no coincide con uno sin nombre")
        assertNull(
            avisoDeReactivacionPrevia("Rincón Inventado 615", lista + Consultorio(TobbIds.consultorio(9), "Rincon Inventado 615", activo = true)),
            "si también hay uno activo con ese nombre, turnos responde duplicado",
        )
    }
}
