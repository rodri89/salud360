package com.salud360.core.data

import app.cash.sqldelight.async.coroutines.synchronous
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.mappers.toRow
import com.salud360.core.database.Salud360Db
import com.salud360.core.database.TransaccionesEnFila
import com.salud360.core.model.turnos.Turno
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Arreglo «la tarjeta del turno recién asignado no aparece hasta salir y volver» (2026-12-30). Los drivers de SQLDelight
 * guardan la transacción en curso en un solo lugar: el de la web, uno por driver (una sola conexión, sentencias de verdad
 * asíncronas); el de JDBC, uno por hilo. Si dos `db.transaction {}` corren a la vez (en la agenda: `refrescar` del día y
 * `cargarSemana` después del alta), la segunda se anida en la primera por error, y la que termina última deja anotada una
 * transacción ya cerrada: desde ahí ningún cambio avisa a las listas que observan la base. Acá se reproduce con dos
 * corrutinas en un solo hilo (`runBlocking`), que es lo que pasa en la web. Datos inventados.
 */
class TransaccionesALaVezTest {
    private val fecha = LocalDate(2026, 12, 30)

    private fun turno(n: Int) = Turno("tobb-t$n", "tobb-p$n", "tobb-m1", "tobb-c1", fecha, LocalTime(9, n))

    private suspend fun base(envolver: (SqlDriver) -> SqlDriver): Salud360Db {
        val driver = envolver(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY))
        Salud360Db.Schema.synchronous().create(driver)
        return Salud360Db(driver)
    }

    /** Dos transacciones que se pisan y, después, un turno nuevo: ¿lo ve la lista que observa el día? */
    private suspend fun laListaVeElTurnoNuevo(db: Salud360Db): Boolean = runBlocking {
        val q = db.turnosQueries
        val visto = MutableStateFlow<List<Turno>?>(null)
        val observador = launch { q.turnosDelDia("tobb-m1", "tobb-c1", fecha.toString()).flujoLista { it.toModel() }.collect { visto.value = it } }
        visto.first { it != null }
        val a = launch { db.transaction { q.upsertTurno(turno(1).toRow(1, dirty = false)); yield(); yield() } }
        val b = launch { db.transaction { yield(); q.upsertTurno(turno(2).toRow(1, dirty = false)); yield(); yield(); yield() } }
        joinAll(a, b)
        // El alta del turno: lo que hace `AgendaTurnosOnline.registrar` con la respuesta de turnos.
        db.transaction { q.upsertTurno(turno(3).toRow(1, dirty = false)) }
        val ve = withTimeoutOrNull(3_000) { visto.first { lista -> lista?.any { it.id == "tobb-t3" } == true } } != null
        observador.cancel()
        ve
    }

    @Test
    fun sin_poner_en_fila_las_transacciones_el_turno_nuevo_no_llega_a_la_lista() = runBlocking {
        // El defecto de los drivers, tal cual: documenta por qué hace falta [TransaccionesEnFila].
        assertEquals(false, laListaVeElTurnoNuevo(base { it }))
    }

    @Test
    fun con_las_transacciones_en_fila_el_turno_nuevo_llega_a_la_lista() = runBlocking {
        assertEquals(true, laListaVeElTurnoNuevo(base { TransaccionesEnFila(it) }))
    }
}
