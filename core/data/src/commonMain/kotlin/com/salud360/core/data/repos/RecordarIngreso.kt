package com.salud360.core.data.repos

import com.salud360.core.data.admin.AlmacenDeTexto
import com.salud360.core.model.auth.Credenciales

/**
 * «Recordar este mail» y «Recordar contraseña» de la pantalla de ingreso. El mail va en [almacen] (`Settings`, como siempre); la
 * contraseña, cifrada en [credencial] y nunca en `Settings`. Cerrar sesión no borra nada de esto: al volver a ingresar (también
 * cuando la sesión vence al cambiar el día) los campos aparecen cargados.
 */
class RecordarIngreso(
    private val almacen: AlmacenDeTexto,
    private val credencial: CredencialRecordada,
) {
    /** Las dos casillas. La contraseña nunca se recuerda sin el mail. */
    data class Marcas(val email: Boolean, val password: Boolean)

    /** Lo que muestra el ingreso al abrirse. */
    data class Recordado(val email: String, val password: String, val marcas: Marcas)

    suspend fun cargar(): Recordado {
        credencial.leer()?.let { return Recordado(it.email, it.password, Marcas(email = true, password = true)) }
        val email = almacen.leer(CLAVE_EMAIL)?.takeIf { it.isNotBlank() }
        return Recordado(email ?: "", "", Marcas(email = email != null, password = false))
    }

    /** Destildar el mail lo olvida enseguida y destilda (y borra) también la contraseña. Tildarlo no guarda nada todavía. */
    suspend fun marcarEmail(v: Boolean, marcas: Marcas): Marcas {
        if (v) return marcas.copy(email = true)
        almacen.borrar(CLAVE_EMAIL)
        credencial.borrar()
        return Marcas(email = false, password = false)
    }

    /** Tildar la contraseña tilda también el mail (se guardan recién con un ingreso que sale bien); destildarla la borra enseguida. */
    suspend fun marcarPassword(v: Boolean, marcas: Marcas): Marcas {
        if (v) return Marcas(email = true, password = true)
        credencial.borrar()
        return marcas.copy(password = false)
    }

    /**
     * Después de cada intento de ingreso. La contraseña se guarda solo con un ingreso **con conexión** que sale bien (sin señal nadie
     * la validó); el mail, como siempre, también con el de sin señal y con licencia vencida. Si turnos rechaza la contraseña
     * recordada, se borra. Devuelve `true` si hay que vaciar el campo de la contraseña.
     */
    suspend fun despuesDelIngreso(email: String, password: String, marcas: Marcas, resultado: ResultadoLogin): Boolean {
        val mail = email.trim().lowercase()
        when (resultado) {
            is ResultadoLogin.Ok -> {
                guardarEmail(mail, marcas)
                when {
                    !marcas.password -> credencial.borrar()
                    !resultado.offline -> credencial.guardar(Credenciales(mail, password))
                }
            }
            is ResultadoLogin.LicenciaVencida -> guardarEmail(mail, marcas)
            is ResultadoLogin.CredencialesInvalidas -> {
                val recordada = credencial.leer() ?: return false
                if (recordada.email.equals(mail, ignoreCase = true) && recordada.password == password) {
                    credencial.borrar()
                    return true
                }
            }
            ResultadoLogin.SinConexionYSinSesionPrevia, is ResultadoLogin.Error -> Unit
        }
        return false
    }

    private fun guardarEmail(mail: String, marcas: Marcas) {
        if (marcas.email) almacen.guardar(CLAVE_EMAIL, mail) else almacen.borrar(CLAVE_EMAIL)
    }

    private companion object {
        /** La misma clave que usaba `LoginViewModel`: el mail ya recordado sigue. */
        const val CLAVE_EMAIL = "login.email_recordado"
    }
}
