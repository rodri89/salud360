package com.salud360.core.data.consultorio

import com.salud360.core.data.admin.AVISO_TELEFONO
import com.salud360.core.data.admin.MAXIMO_TEXTO_CONSULTORIO
import com.salud360.core.data.admin.limpiarTelefono
import com.salud360.core.data.admin.normalizarNombre
import com.salud360.core.model.turnos.Consultorio

// Spec 010, cambio del 2026-12-28 (RF-57, RF-57b, RF-61b, RF-66b; definiciones «Datos normalizados del consultorio» y «Sin
// teléfono»): nombre, dirección y teléfono de un consultorio como los compara y los manda la app. Iguales a
// `ConsultoriosReglas::validarEdicion` y `::mismosDatos` de turnos: nombre y dirección sin espacios de más (recortar no es un
// cambio); teléfono con solo sus dígitos y sin ceros adelante (turnos lo guarda como número), y vacío = `0`.

const val TEXTO_SIN_TELEFONO = "Sin teléfono"

const val LEYENDA_CAMBIO_DE_NOMBRE_O_DIRECCION =
    "Cambiar el nombre o la dirección cambia cómo aparece el consultorio en la web de turnos (su página «consultorio=…») y en los recordatorios de turnos"
const val LEYENDA_SIN_TELEFONO = "Sin teléfono: turnos lo guarda como 0 y así lo van a ver sus recordatorios"

const val AVISO_REACTIVACION_PREVIA =
    "Ya hay un consultorio inactivo con ese nombre: al agregar se reactiva con su dirección y su teléfono, y se le aplican el ícono y los colores elegidos."

private val ESPACIOS_DE_MAS = Regex("\\s+")
private val SEPARADORES_DEL_TELEFONO = setOf(' ', '\t', '-', '(', ')')

/** Los tres datos normalizados. [telefono] es como lo guarda turnos: solo dígitos y sin ceros adelante (`0` = sin teléfono). */
data class DatosNormalizados(val nombre: String, val direccion: String, val telefono: String)

/** Un texto sin espacios al principio ni al final y con los del medio de a uno, como `limpiar` de turnos. */
private fun recortar(texto: String): String = texto.trim().replace(ESPACIOS_DE_MAS, " ")

/**
 * El teléfono como lo guarda turnos: sin espacios, guiones ni paréntesis y sin ceros adelante; vacío o solo ceros → `0`. Un
 * texto con otra cosa que dígitos queda limpio de separadores (no es válido: lo dice [validarDatosAlEditar]).
 */
fun telefonoNormalizado(telefono: String): String {
    val limpio = telefono.trim().filterNot { it in SEPARADORES_DEL_TELEFONO }
    if (!limpio.all { it in '0'..'9' }) return limpio
    return limpio.trimStart('0').ifEmpty { "0" }
}

fun normalizarDatos(nombre: String, direccion: String, telefono: String): DatosNormalizados =
    DatosNormalizados(recortar(nombre), recortar(direccion), telefonoNormalizado(telefono))

/** RF-57b: los datos en edición son los que tiene turnos (entonces «Guardar datos» queda deshabilitado). */
fun mismosDatos(edicion: DatosNormalizados, deTurnos: Consultorio): Boolean =
    edicion == normalizarDatos(deTurnos.nombre, deTurnos.direccion, deTurnos.telefono)

enum class CampoDeDatos { NOMBRE, DIRECCION, TELEFONO }

/** Lo que se manda a turnos ([datos], null si hay errores) y los errores por campo. */
data class DatosAlEditar(val datos: DatosNormalizados?, val errores: Map<CampoDeDatos, String>)

/**
 * RF-57: al editar, nombre y dirección obligatorios y hasta 255 (los máximos del alta de la 007; turnos aplica además el
 * largo real de sus columnas y lo dice en su mensaje); el teléfono es **opcional**: vacío = `0`, y si viene, solo dígitos y
 * hasta 15 (`limpiarTelefono` de la 007). En el alta sigue siendo obligatorio (`datosDeConsultorio`).
 */
fun validarDatosAlEditar(nombre: String, direccion: String, telefono: String): DatosAlEditar {
    val n = recortar(nombre)
    val d = recortar(direccion)
    val errores = buildMap {
        when {
            n.isEmpty() -> put(CampoDeDatos.NOMBRE, "Falta el nombre del consultorio")
            n.length > MAXIMO_TEXTO_CONSULTORIO -> put(CampoDeDatos.NOMBRE, "El nombre puede tener hasta $MAXIMO_TEXTO_CONSULTORIO caracteres")
        }
        when {
            d.isEmpty() -> put(CampoDeDatos.DIRECCION, "Falta la dirección del consultorio")
            d.length > MAXIMO_TEXTO_CONSULTORIO -> put(CampoDeDatos.DIRECCION, "La dirección puede tener hasta $MAXIMO_TEXTO_CONSULTORIO caracteres")
        }
        if (telefono.isNotBlank() && limpiarTelefono(telefono) == null) put(CampoDeDatos.TELEFONO, AVISO_TELEFONO)
    }
    return DatosAlEditar(if (errores.isEmpty()) normalizarDatos(nombre, direccion, telefono) else null, errores)
}

/** «Sin teléfono»: turnos informa `0`; en el editor se muestra vacío. */
fun telefonoParaMostrar(telefono: String): String = telefonoNormalizado(telefono).let { if (it == "0") "" else it }

/** En el listado, el teléfono `0` (o vacío) se lee «Sin teléfono». */
fun telefonoDelListado(telefono: String): String = telefonoParaMostrar(telefono).ifEmpty { TEXTO_SIN_TELEFONO }

/**
 * RF-61b: con el nombre o la dirección (normalizados) distintos de los de turnos, la leyenda de lo que cambia en la web y en
 * los recordatorios; con el teléfono vacío, la de «Sin teléfono». Las dos dejan guardar igual.
 */
fun leyendasDeDatos(nombre: String, direccion: String, telefono: String, deTurnos: Consultorio): List<String> {
    val edicion = normalizarDatos(nombre, direccion, telefono)
    val actual = normalizarDatos(deTurnos.nombre, deTurnos.direccion, deTurnos.telefono)
    return listOfNotNull(
        LEYENDA_CAMBIO_DE_NOMBRE_O_DIRECCION.takeIf { edicion.nombre != actual.nombre || edicion.direccion != actual.direccion },
        LEYENDA_SIN_TELEFONO.takeIf { edicion.telefono == "0" },
    )
}

/**
 * RF-66b: el aviso del alta cuando el nombre (normalizado como en la 007) coincide con un consultorio **inactivo** de la lista
 * del dispositivo y con ningún activo (con un activo, turnos responde duplicado). Es solo un aviso: lo decide turnos.
 */
fun avisoDeReactivacionPrevia(nombre: String, consultorios: List<Consultorio>): String? {
    val buscado = normalizarNombre(nombre)
    if (buscado.isEmpty()) return null
    val iguales = consultorios.filter { it.nombre.isNotBlank() && normalizarNombre(it.nombre) == buscado }
    return if (iguales.any { !it.activo } && iguales.none { it.activo }) AVISO_REACTIVACION_PREVIA else null
}
