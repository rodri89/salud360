package com.salud360.core.data.odontologia

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.number

/**
 * Los textos de la HC de odontología (spec 101), tal cual la web: una sola fuente para la definición, las pantallas y los
 * tests. Los avisos que llevan datos (extensión, tamaño) se arman en `Radiografias.kt`.
 */
object TextosOdontologia {
    // ---------- Secciones (RF-3) ----------
    const val ALERTA_MEDICA = "Alerta Médica"
    const val RADIOGRAFIAS = "Radiografías"
    const val ODONTOGRAMA = "Odontograma"
    const val PLAN_TRATAMIENTO = "Plan de Tratamiento"
    const val TRABAJO_REALIZADO = "Trabajo Realizado"
    val TITULOS_SECCIONES = listOf(ALERTA_MEDICA, RADIOGRAFIAS, ODONTOGRAMA, PLAN_TRATAMIENTO, TRABAJO_REALIZADO)

    /** Spec 102, RF-50b: debajo de la cabecera mientras la HC se lee de la web. */
    const val AVISO_SOLO_LECTURA = "La historia clínica de odontología se puede consultar; la carga se hace en la web por ahora"

    /** Spec 102, RF-50: lo que contesta el repositorio si algo intenta escribir mientras rige la lectura. */
    /** Spec 102, RF-54: la cabecera de la vista de «Nueva consulta» (con la fecha de hoy y [SOLO_LECTURA]). */
    const val TITULO_VISTA_SIN_CONSULTA = "Historia clínica de odontología"
    const val SOLO_LECTURA = "Solo lectura"

    /** Spec 102, RF-47: en lugar de la imagen o el archivo que no llegó, con «Reintentar». */
    const val NO_SE_PUDO_TRAER_ARCHIVO = "No se pudo traer el archivo"
    const val REINTENTAR = "Reintentar"

    /** Spec 102, RF-47b. */
    const val SIN_ESPACIO_PARA_EL_ARCHIVO = "No hay espacio en el dispositivo para guardar el archivo"

    /** Spec 102, RF-47c. */
    const val SIN_APP_PARA_ABRIR = "No hay una aplicación para abrir este archivo en el dispositivo"

    const val NO_SE_CARGA_EN_LA_APP = "La historia clínica de odontología es de solo lectura: la carga se hace en la web"

    // ---------- Alerta Médica (RF-8b, RF-8c, RF-10, RF-11) ----------
    const val ALERTA = "Alerta:"
    const val SI = "SI"
    const val NO = "NO"
    const val DESCRIPCION_ALERTA = "Descripción de la alerta"
    const val AYUDA_DESCRIPCION_ALERTA = "Ingrese los detalles de la alerta médica..."
    const val ALERTA_GUARDADA = "ALERTA MÉDICA GUARDADA"
    const val ALERTA_FALLO = "ALERTA MÉDICA FALLO"

    // ---------- Radiografías (RF-20 a RF-27) ----------
    const val SUBIR_NUEVA_RADIOGRAFIA = "Subir Nueva Radiografía"
    const val TITULO_OPCIONAL = "Título (opcional)"
    const val AYUDA_TITULO = "Ej: Radiografía Panorámica"
    const val DESCRIPCION_OPCIONAL = "Descripción (opcional)"
    const val AYUDA_DESCRIPCION_RADIOGRAFIA = "Descripción de la radiografía"
    const val SELECCIONAR_IMAGEN = "Seleccionar Imagen"
    const val FORMATOS_PERMITIDOS = "Formatos permitidos: JPG, JPEG, PNG. Tamaño máximo: 10MB"
    const val SUBIR_RADIOGRAFIA = "Subir Radiografía"
    const val SELECCIONE_IMAGEN = "Por favor seleccione una imagen"
    const val IMAGEN_NO_VALIDA = "Error: El archivo no es una imagen válida"
    const val RADIOGRAFIA_SUBIDA = "Radiografía subida correctamente"
    const val ERROR_GUARDAR_RADIOGRAFIA = "Error: No se pudo guardar la radiografía en el dispositivo"
    const val RADIOGRAFIAS_DEL_PACIENTE = "Radiografías del Paciente"
    const val SIN_RADIOGRAFIAS = "No hay radiografías cargadas para este paciente."
    const val RADIOGRAFIA = "Radiografía"
    const val CONFIRMAR_ELIMINAR_RADIOGRAFIA = "¿Está seguro de eliminar esta radiografía?"
    const val RADIOGRAFIA_ELIMINADA = "Radiografía eliminada"
    const val ERROR_ELIMINAR_RADIOGRAFIA = "Error al eliminar radiografía"

    // ---------- Odontograma (RF-8b, RF-30) ----------
    const val TIEMPO_ESTIMADO = "Tiempo estimado"
    const val AYUDA_TIEMPO_ESTIMADO = "12 meses"
    const val PLAN_TRATAMIENTO_CAMPO = "Plan Tratamiento"
    const val AYUDA_PLAN_TRATAMIENTO = "Describa el plan de tratamiento"
    const val ODONTOGRAMA_GUARDADO = "Odontograma guardado correctamente"

    // ---------- Plan de Tratamiento y Trabajo Realizado (RF-50 a RF-69b) ----------
    const val FECHA = "Fecha"
    const val TRABAJO_A_REALIZAR = "Trabajo a realizar"
    const val AYUDA_TRABAJO_A_REALIZAR = "Describa el trabajo a realizar"
    const val COMPLETADO = "Completado"
    const val ACCION = "Acción"
    const val AYUDA_TRABAJO_REALIZADO = "Describa el trabajo realizado"
    const val DEBE = "Debe"
    const val HABER = "Haber"
    const val SALDO = "Saldo"
    const val AGREGAR = "Agregar"
    const val INGRESE_TRABAJO_A_REALIZAR = "Debe ingresar el trabajo a realizar"
    const val INGRESE_TRABAJO_REALIZADO = "Debe ingresar el trabajo realizado"
    const val INGRESE_FECHA = "Debe ingresar la fecha"
    const val TRABAJO_AGREGADO = "TRABAJO AGREGADO"
    const val FECHA_ACTUALIZADA = "FECHA ACTUALIZADA"
    const val MARCADO_COMPLETADO = "TRABAJO MARCADO COMO COMPLETADO"
    const val MARCADO_PENDIENTE = "TRABAJO MARCADO COMO PENDIENTE"
    const val CONFIRMAR_ELIMINAR_TRABAJO = "¿Está seguro de eliminar este trabajo?"
    const val TRABAJO_ELIMINADO = "TRABAJO ELIMINADO"
    const val ERROR_AGREGAR_TRABAJO = "ERROR AL AGREGAR TRABAJO"
    const val ERROR_ACTUALIZAR_FECHA = "ERROR AL ACTUALIZAR FECHA"
    const val ERROR_ACTUALIZAR_ESTADO = "ERROR AL ACTUALIZAR ESTADO"
    const val ERROR_ELIMINAR = "ERROR AL ELIMINAR"

    // ---------- Edición de filas (cambio del 2026-11-20: RF-56 a RF-56d, RF-69c a RF-69f, RF-77) ----------
    const val EDITAR = "Editar"
    const val EDITAR_TRABAJO_A_REALIZAR = "Editar trabajo a realizar"
    const val EDITAR_TRABAJO_REALIZADO = "Editar trabajo realizado"
    const val GUARDAR = "Guardar"
    const val CANCELAR = "Cancelar"
    const val TRABAJO_ACTUALIZADO = "TRABAJO ACTUALIZADO"
    const val ERROR_ACTUALIZAR_TRABAJO = "ERROR AL ACTUALIZAR TRABAJO"
    const val TRABAJO_YA_NO_EXISTE = "EL TRABAJO YA NO EXISTE"
}

private fun Int.dos(): String = toString().padStart(2, '0')

/** RF-75 (DW-11): dd/mm/aaaa, el formato de la app. */
fun fechaParaMostrar(fecha: LocalDate): String = "${fecha.day.dos()}/${fecha.month.number.dos()}/${fecha.year}"

/** RF-75 (DW-11): dd/mm/aaaa hh:mm, en 24 horas y sin segundos. */
fun fechaHoraParaMostrar(fechaHora: LocalDateTime): String =
    "${fechaParaMostrar(fechaHora.date)} ${fechaHora.hour.dos()}:${fechaHora.minute.dos()}"
