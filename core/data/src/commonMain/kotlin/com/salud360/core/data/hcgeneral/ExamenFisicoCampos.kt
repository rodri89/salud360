package com.salud360.core.data.hcgeneral

import com.salud360.core.model.especialidad.CampoExamenFisico
import com.salud360.core.model.especialidad.EspecialidadDefinition
import com.salud360.core.model.especialidad.TipoConsultaDef

/** Cómo se pinta un campo común del examen físico. */
enum class ModoCampoExamen { OCULTO, LECTURA, EDITABLE }

/**
 * Modo de [campo] con [valor] en una consulta de [def]. Los de [camposExamenDelTipo] se editan y, con la consulta en
 * lectura, se ven solo si tienen valor. Los de [EspecialidadDefinition.examenFisicoSoloLectura] (HC general: FC y CA) se
 * ven solo para leer y solo si tienen valor, aunque la consulta esté abierta ("Decidido" 6 del plan). Las especialidades
 * sin estos últimos quedan como siempre (RF-33). Si el [tipo] de consulta fija sus campos (pediatría, «Enfermedad»), los
 * demás se ocultan aunque tengan valor: no se borran, solo no se ven.
 */
fun modoCampoExamen(
    def: EspecialidadDefinition,
    campo: CampoExamenFisico,
    valor: String,
    soloLectura: Boolean,
    tipo: TipoConsultaDef? = null,
): ModoCampoExamen = when {
    campo in camposExamenDelTipo(def, tipo) -> when {
        !soloLectura -> ModoCampoExamen.EDITABLE
        valor.isNotBlank() -> ModoCampoExamen.LECTURA
        else -> ModoCampoExamen.OCULTO
    }
    tipo?.examenFisicoCampos != null -> ModoCampoExamen.OCULTO
    campo in def.examenFisicoSoloLectura && valor.isNotBlank() -> ModoCampoExamen.LECTURA
    else -> ModoCampoExamen.OCULTO
}

/** Campos comunes del examen físico que se cargan en [tipo]: los del tipo si los fija; si no (o sin tipo), los de la especialidad. */
fun camposExamenDelTipo(def: EspecialidadDefinition, tipo: TipoConsultaDef?): Set<CampoExamenFisico> =
    tipo?.examenFisicoCampos ?: def.examenFisicoCampos

/** true si el examen físico de [tipo] muestra percentilos: lo del tipo si lo fija; si no, lo de la especialidad. */
fun percentilosDelTipo(def: EspecialidadDefinition, tipo: TipoConsultaDef?): Boolean =
    tipo?.conPercentilos ?: def.conPercentilos

/**
 * true si el examen físico muestra el enlace «Ver curvas de crecimiento»: con percentilos y, si la especialidad tiene una
 * sección de curvas ([renderCurvas]), solo en los tipos de consulta que la incluyen (pediatría: «Control de salud» sí,
 * «Enfermedad» no, tipo desconocido no). Sin esa sección (desarrollo infantil) el enlace es la única forma de verlas: sigue.
 */
fun muestraEnlaceCurvas(def: EspecialidadDefinition, tipo: TipoConsultaDef?, renderCurvas: String): Boolean {
    if (!percentilosDelTipo(def, tipo)) return false
    val seccionesDeCurvas = def.secciones.filter { it.renderKey == renderCurvas }.map { it.id }
    if (seccionesDeCurvas.isEmpty()) return true
    return tipo != null && tipo.secciones.any { it in seccionesDeCurvas }
}
