package com.salud360.core.data.admin

import com.russhwolf.settings.Settings
import com.salud360.core.model.Id
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Un almacén clave-valor de texto que persiste (en la app, `Settings`; en los tests, un mapa). */
interface AlmacenDeTexto {
    fun leer(clave: String): String?
    fun guardar(clave: String, valor: String)
    fun borrar(clave: String)
}

/** `Settings` (web, Android e iOS) como [AlmacenDeTexto]. */
fun Settings.comoAlmacenDeTexto(): AlmacenDeTexto = object : AlmacenDeTexto {
    override fun leer(clave: String) = getStringOrNull(clave)
    override fun guardar(clave: String, valor: String) = putString(clave, valor)
    override fun borrar(clave: String) = remove(clave)
}

/**
 * Spec 007 (T5, RF-3, RF-4, RF-9): la [Vigencia] de cada catálogo del administrador (especialidades y consultorios): de qué
 * turnos vino y qué ids trajo. Se guarda en `Settings` (sin migración, D1) y se expone como `StateFlow` para combinar con la
 * base. Solo la escribe un catálogo del administrador completo y correcto (T6) y la limpieza de la 007.
 */
class VigenciaDelCatalogo(private val almacen: AlmacenDeTexto) {
    enum class Catalogo(val clave: String) {
        ESPECIALIDADES("${PREFIJO}especialidades"),
        CONSULTORIOS("${PREFIJO}consultorios"),
    }

    @Serializable
    private data class Guardada(val origen: String? = null, val ids: List<Id> = emptyList())

    private val flujos = Catalogo.entries.associateWith { MutableStateFlow(leerGuardada(it)) }

    fun vigencia(catalogo: Catalogo): Vigencia? = flujos.getValue(catalogo).value

    fun observar(catalogo: Catalogo): StateFlow<Vigencia?> = flujos.getValue(catalogo)

    /** La vigencia de un catálogo completo y correcto: reemplaza la anterior (vacía también vale). */
    fun fijar(catalogo: Catalogo, vigencia: Vigencia) {
        almacen.guardar(catalogo.clave, json.encodeToString(Guardada.serializer(), Guardada(vigencia.origen, vigencia.ids.toList())))
        flujos.getValue(catalogo).value = vigencia
    }

    /** Ninguna vigencia (RF-32): nada es elegible hasta el próximo catálogo del administrador. */
    fun borrarTodo() {
        Catalogo.entries.forEach {
            almacen.borrar(it.clave)
            flujos.getValue(it).value = null
        }
    }

    private fun leerGuardada(catalogo: Catalogo): Vigencia? {
        val texto = almacen.leer(catalogo.clave) ?: return null
        val g = runCatching { json.decodeFromString(Guardada.serializer(), texto) }.getOrNull() ?: return null
        return Vigencia(g.origen, g.ids.toSet())
    }

    companion object {
        const val PREFIJO = "catalogo007."
        private val json = Json { ignoreUnknownKeys = true }
    }
}
