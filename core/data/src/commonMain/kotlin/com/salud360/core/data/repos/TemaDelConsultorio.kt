package com.salud360.core.data.repos

import com.salud360.core.data.admin.AlmacenDeTexto
import com.salud360.core.data.consultorio.ConsultorioParaElTema
import com.salud360.core.data.consultorio.EstiloInformado
import com.salud360.core.data.consultorio.TemaDeLaApp
import com.salud360.core.data.consultorio.consultorioDelTema
import com.salud360.core.data.consultorio.temaDeLaApp
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.flujoUno
import com.salud360.core.database.Salud360Db
import com.salud360.core.model.Id
import com.salud360.core.model.auth.Rol
import com.salud360.core.model.auth.Sesion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Spec 010 (plan §6.3; RF-22 a RF-29, RF-33, RF-34): el tema de la app para la sesión. Junta la sesión con la copia del
 * consultorio del tema (que cambia con los catálogos y el refresco de `EstiloDeConsultorios`) y lo arma con `temaDeLaApp`.
 *
 * El último consultorio del tema aplicado se guarda por usuario (`tema010.ultimo.<usuarioId>`; vacío = el estilo por defecto):
 * lo usa la secretaria que se queda sin consultorios activos (RF-33), y una sesión nunca ve el de otro usuario (RF-34).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TemaDelConsultorio(
    private val db: Salud360Db,
    private val almacen: AlmacenDeTexto,
    sesion: StateFlow<Sesion?> = MutableStateFlow(null),
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    /** El consultorio del tema de la sesión actual (null: sin tema). Lo usa `App` para refrescarlo (RF-30). */
    val consultorioDelTemaId: StateFlow<Id?> = sesion.map { idDelTema(it) }.stateIn(scope, SharingStarted.Eagerly, null)

    /** El tema de la sesión actual, o null: se dibuja como hoy (sin sesión, administrador o sin consultorio del tema). */
    val tema: StateFlow<TemaDeLaApp?> = sesion.flatMapLatest { temaDe(it) }.stateIn(scope, SharingStarted.Eagerly, null)

    /** El último consultorio del tema aplicado a [usuarioId], o null (nunca tuvo, o el último fue el estilo por defecto). */
    fun ultimoAplicado(usuarioId: Id): Id? = almacen.leer(clave(usuarioId))?.takeIf { it.isNotEmpty() }

    /** El tema de [sesion], que sigue a los cambios de la copia del consultorio. */
    fun temaDe(sesion: Sesion?): Flow<TemaDeLaApp?> {
        if (sesion == null) return flowOf(null)
        val id = idDelTema(sesion) ?: return flowOf(null)
        val nombreUsuario = "${sesion.usuario.nombre} ${sesion.usuario.apellido}"
        return db.turnosQueries.consultorioPorId(id).flujoUno { it.toModel() }.map { c ->
            val paraElTema = ConsultorioParaElTema(id, nombre = c?.nombre, estilo = c?.estiloGuardado() ?: EstiloInformado.SinDato, icono = c?.iconoRuta)
            temaDeLaApp(paraElTema, nombreUsuario, sesion.usuario.rol)
        }
    }

    /** El consultorio del tema según el rol, anotando el último aplicado del usuario (salvo cuando se usa: secretaria sin ninguno). */
    private fun idDelTema(sesion: Sesion?): Id? {
        if (sesion == null || sesion.usuario.rol == Rol.ADMIN) return null
        val usuarioId = sesion.usuario.id
        val activos = sesion.secretaria?.consultorioIds.orEmpty().filter { it.isNotBlank() && it != "0" }.distinct()
        val id = consultorioDelTema(sesion.usuario.rol, sesion.medico?.consultorioId, activos, ultimoAplicado(usuarioId))
        val usaElUltimo = sesion.usuario.rol == Rol.SECRETARIA && activos.isEmpty()
        if (!usaElUltimo) almacen.guardar(clave(usuarioId), id.orEmpty())
        return id
    }

    private fun clave(usuarioId: Id) = "tema010.ultimo.$usuarioId"
}
