package com.salud360.core.data.odontologia

import com.salud360.core.data.network.hc.HcLicenciaRequest
import com.salud360.core.data.network.hc.LicenciaOdontologiaDto
import com.salud360.core.data.network.hc.LicenciasOdontologiaDto
import com.salud360.core.model.Id
import com.salud360.core.model.TobbIds
import com.salud360.core.model.auth.Licencia

// Licencias de odontología en el panel del administrador (spec 102, RF-35 a RF-37, D5): se leen de la web al abrir el panel y
// se guardan allá; quedan **solo en memoria** (la tabla `licencia` del dispositivo es de pediatría). Puro: arma lo que muestra
// el panel a partir de la respuesta de `GET licencias`.

object TextosLicenciaOdontologia {
    /** RF-35. */
    fun variasFilas(filas: Int): String = "Tiene $filas licencias en la web; se usa la primera"

    /** RF-37: ningún usuario médico activo de la web tiene su número de médico de turnos. */
    const val NO_VINCULADO = "No está vinculado en la web de odontología: el administrador de la web tiene que cargarle su número de médico de turnos"

    /** RF-37: el número está en más de un usuario de la web. */
    const val DUPLICADO = "Está vinculado más de una vez en la web de odontología: el administrador de la web tiene que corregirlo"

    /** T19: el título de la sección del panel y lo que dice si ningún médico tiene odontología habilitada. */
    const val TITULO = "Odontología"
    const val SIN_MEDICOS = "Ningún médico tiene la historia clínica de odontología habilitada."
    const val SIN_LICENCIA = "Sin licencia de odontología en la web"
    const val LEYENDO = "Trayendo las licencias de odontología de la web…"

    /** RF-36: los avisos del panel al guardar. */
    const val GUARDADA = "Licencia de odontología guardada"
    const val CARGADA = "Licencia de odontología cargada"
    const val RENOVADA = "Licencia de odontología renovada"
    fun noGuardada(motivo: String): String = "No se pudo guardar la licencia de odontología: $motivo"
}

/** Lo que muestra el panel de un médico con odontología habilitada. */
sealed interface LicenciaOdontologiaDelPanel {
    val medicoId: Id

    /** La licencia que usa la web (RF-30b), con su estado según la web y cuántas filas tiene el médico. */
    data class ConLicencia(
        override val medicoId: Id,
        val licencia: Licencia,
        val vencida: Boolean,
        val porVencer: Boolean,
        val filas: Int,
    ) : LicenciaOdontologiaDelPanel {
        /** RF-35: con más de una fila, el aviso; si no, `null`. */
        val aviso: String? get() = if (filas > 1) TextosLicenciaOdontologia.variasFilas(filas) else null
    }

    /** Vinculado en la web sin ninguna fila: se le puede cargar una (alta, RF-36). */
    data class SinLicencia(override val medicoId: Id) : LicenciaOdontologiaDelPanel

    /** RF-37: sin vínculo (o con más de uno) en la web; se muestra con [motivo] y no se le puede cargar la licencia. */
    data class NoVinculado(override val medicoId: Id, val motivo: String) : LicenciaOdontologiaDelPanel
}

/** Una licencia de la web como la muestra el panel. */
fun licenciaDelPanel(d: LicenciaOdontologiaDto): LicenciaOdontologiaDelPanel.ConLicencia {
    val medicoId = TobbIds.medico(d.medicoIdTobb)
    return LicenciaOdontologiaDelPanel.ConLicencia(
        medicoId = medicoId,
        licencia = Licencia(medicoId, fechaExpiracion = d.vence, fechaAviso = d.avisoDesde, importe = d.importe, activo = d.activo == 1),
        vencida = d.vencida == 1,
        porVencer = d.porVencer == 1,
        filas = d.filas,
    )
}

/**
 * RF-35, RF-37: una entrada por cada médico de [medicosConOdontologia] (ids de la app), en ese orden: con su licencia, sin fila
 * o sin vínculo (con el motivo). Los que la web no informa, o que no son de turnos, no están vinculados.
 */
fun panelDeLicenciasOdontologia(medicosConOdontologia: List<Id>, r: LicenciasOdontologiaDto): List<LicenciaOdontologiaDelPanel> {
    val porNumero = r.licencias.associateBy { it.medicoIdTobb }
    val sinLicencia = r.medicosSinLicencia.toSet()
    val duplicados = r.medicosDuplicados.toSet()
    return medicosConOdontologia.distinct().map { id ->
        val numero = TobbIds.numero(id)
        when {
            numero == null -> LicenciaOdontologiaDelPanel.NoVinculado(id, TextosLicenciaOdontologia.NO_VINCULADO)
            numero in duplicados -> LicenciaOdontologiaDelPanel.NoVinculado(id, TextosLicenciaOdontologia.DUPLICADO)
            numero in porNumero -> licenciaDelPanel(porNumero.getValue(numero))
            numero in sinLicencia -> LicenciaOdontologiaDelPanel.SinLicencia(id)
            else -> LicenciaOdontologiaDelPanel.NoVinculado(id, TextosLicenciaOdontologia.NO_VINCULADO)
        }
    }
}

/** El cuerpo de `PUT licencias/{n}` con lo que cargó el administrador. */
fun pedidoDeLicencia(l: Licencia): HcLicenciaRequest =
    HcLicenciaRequest(vence = l.fechaExpiracion, avisoDesde = l.fechaAviso, importe = l.importe, activo = if (l.activo) 1 else 0)
