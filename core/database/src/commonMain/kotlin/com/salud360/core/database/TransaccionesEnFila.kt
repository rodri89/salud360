package com.salud360.core.database

import app.cash.sqldelight.Query
import app.cash.sqldelight.Transacter
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex

/**
 * Pone en fila las transacciones de nivel superior de [driver]: una por vez. Las anidadas (pedidas desde la misma corrutina
 * que abrió la transacción, o desde una hija suya) pasan sin esperar, como siempre.
 *
 * Por qué: los drivers de SQLDelight guardan la transacción en curso en un solo lugar (el de la web, uno por driver: una
 * sola conexión y sentencias de verdad asíncronas). Si dos corrutinas abren una transacción a la vez, la segunda se anida en
 * la primera por error, y la que termina última deja anotada una transacción ya cerrada: desde ahí los cambios se guardan
 * pero ya no avisan a las consultas observadas (`asFlow`), y las listas no se actualizan hasta volver a leerlas (el turno
 * recién asignado que no aparecía en la agenda hasta salir y volver). Lo usa la web (`DriverFactory.wasmJs.kt`); los demás
 * drivers guardan la transacción por hilo y no suspenden dentro de ella.
 *
 * La fila se libera cuando la transacción de nivel superior termina (al confirmarse o al deshacerse). La transacción en sí
 * la sigue manejando [driver] (en la web, su worker, que guarda la base en IndexedDB al cerrarla).
 */
class TransaccionesEnFila(private val driver: SqlDriver) : SqlDriver by driver {
    private val fila = Mutex()

    /** La corrutina dueña de la transacción de nivel superior abierta, o null. */
    private var duenio: Job? = null

    override fun newTransaction(): QueryResult<Transacter.Transaction> = QueryResult.AsyncValue {
        val job = currentCoroutineContext()[Job]
        if (driver.currentTransaction() != null && esDeLaDuenia(job)) return@AsyncValue driver.newTransaction().await()
        fila.lock()
        val transaccion = try {
            driver.newTransaction().await()
        } catch (e: Throwable) {
            fila.unlock()
            throw e
        }
        duenio = job
        val liberar = {
            if (duenio === job) duenio = null
            if (fila.isLocked) fila.unlock()
        }
        transaccion.afterCommit(liberar)
        transaccion.afterRollback(liberar)
        transaccion
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun esDeLaDuenia(job: Job?): Boolean {
        val d = duenio ?: return false
        var j = job
        while (j != null) {
            if (j === d) return true
            j = j.parent
        }
        return false
    }

    // `SqlDriver by driver` ya delega todo lo demás; se nombran para que quede claro que no cambian.
    override fun <R> executeQuery(
        identifier: Int?, sql: String, mapper: (SqlCursor) -> QueryResult<R>, parameters: Int, binders: (SqlPreparedStatement.() -> Unit)?,
    ): QueryResult<R> = driver.executeQuery(identifier, sql, mapper, parameters, binders)

    override fun execute(identifier: Int?, sql: String, parameters: Int, binders: (SqlPreparedStatement.() -> Unit)?): QueryResult<Long> =
        driver.execute(identifier, sql, parameters, binders)

    override fun currentTransaction(): Transacter.Transaction? = driver.currentTransaction()
    override fun addListener(vararg queryKeys: String, listener: Query.Listener) = driver.addListener(*queryKeys, listener = listener)
    override fun removeListener(vararg queryKeys: String, listener: Query.Listener) = driver.removeListener(*queryKeys, listener = listener)
    override fun notifyListeners(vararg queryKeys: String) = driver.notifyListeners(*queryKeys)
    override fun close() = driver.close()
}
