package com.salud360.core.data.admin

import com.salud360.core.database.Salud360Db

/**
 * Spec 007 (T5, RF-32, D6): una sola vez por dispositivo, al arrancar la app, deja sin pendiente de envío todas las
 * especialidades y los consultorios (sin borrarlos ni cambiarles el estado) y borra la vigencia guardada: lo creado solo en
 * el dispositivo queda no vigente y lo de turnos cambiado a mano, no elegible hasta el próximo catálogo del administrador.
 * La marca queda en el mismo almacén; después no vuelve a correr (así no tapa errores futuros).
 */
class LimpiezaCatalogo007(
    private val db: Salud360Db,
    private val almacen: AlmacenDeTexto,
    private val vigencia: VigenciaDelCatalogo,
) {
    /** true si corrió ahora; false si ya había corrido antes. */
    suspend fun correrSiHaceFalta(): Boolean {
        if (almacen.leer(MARCA) != null) return false
        db.transaction {
            db.authQueries.limpiarEspecialidadesDirty()
            db.turnosQueries.limpiarConsultoriosDirty()
        }
        vigencia.borrarTodo()
        almacen.guardar(MARCA, "1")
        return true
    }

    companion object {
        const val MARCA = "spec007.limpieza_hecha"
    }
}
