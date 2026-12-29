package com.salud360.core.data.repos

import com.salud360.core.data.ahoraMillis
import com.salud360.core.data.files.ArchivoStore
import com.salud360.core.data.lista
import com.salud360.core.data.mappers.toRow
import com.salud360.core.data.network.ApiClient
import com.salud360.core.data.network.hc.HcApiClient
import com.salud360.core.data.network.hc.OdontologiaApiRemota
import com.salud360.core.data.network.hc.PacientesHcApis
import com.salud360.core.data.network.hc.PacientesOdontologiaApi
import com.salud360.core.data.mappers.toModel
import com.salud360.core.data.odontologia.AFECCIONES_HISTORIA_MEDICA
import com.salud360.core.data.odontologia.CAMPO_MEDICACION
import com.salud360.core.data.odontologia.CAMPO_TRATAMIENTO_MEDICO
import com.salud360.core.data.odontologia.ETIQUETA_EN_CURSO
import com.salud360.core.data.odontologia.ETIQUETA_ORTODONCIA
import com.salud360.core.data.odontologia.GRUPOS_EXAMEN_CLINICO
import com.salud360.core.data.odontologia.GRUPOS_EXAMEN_INTRABUCAL
import com.salud360.core.data.odontologia.GrupoParaMostrar
import com.salud360.core.data.odontologia.HistoriaMedicaParaMostrar
import com.salud360.core.data.odontologia.IdsOdontologiaWeb
import com.salud360.core.data.odontologia.LicenciaOdontologiaDelPanel
import com.salud360.core.data.odontologia.TarjetaDeOrtodoncia
import com.salud360.core.data.odontologia.TextosOrtodoncia
import com.salud360.core.data.odontologia.VinculoPorDni
import com.salud360.core.data.odontologia.esDeLaWebOdontologia
import com.salud360.core.data.odontologia.listaDeConsultasDeOdontologia
import com.salud360.core.data.odontologia.respuestaTratamiento
import com.salud360.core.data.odontologia.tarjetaExamenClinico
import com.salud360.core.data.odontologia.tarjetaExamenIntrabucal
import com.salud360.core.data.odontologia.tarjetaHistoriaMedica
import com.salud360.core.data.odontologia.tarjetaPlanDePagos
import com.salud360.core.database.DriverFactory
import com.salud360.core.database.createDatabase
import com.salud360.core.model.TobbIds
import com.salud360.core.model.auth.Medico
import com.salud360.core.model.pacientes.Paciente
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Spec 102 (T20): la HC de odontología contra una API de odontología de verdad, por el mismo camino que la app: perfil (RF-8),
 * cartera (RF-9), vínculo por DNI (RF-22), historia en un pedido (RF-10, guardada con `dirty = 0`), el archivo de una
 * radiografía (RF-11) y, con el token de un administrador, leer y guardar una licencia del panel (RF-35, RF-36), que se deja
 * como estaba.
 *
 * Se saltea sola sin propiedades. **Solo contra la copia local** (turnos local + la API de odontología en el MAMP), nunca contra
 * producción: el médico tiene que tener la licencia vigente y su número de médico de turnos en la web, un paciente de su cartera
 * con el DNI de prueba (inventado) y, para el archivo, una radiografía de ese paciente. Guardar la licencia escribe su
 * `updated_at` en la web aunque se restauren los valores: restaurarlo a mano si se compara la base. Los tokens se crean en el
 * turnos local y se borran al terminar. Nada de eso va en el repo.
 *
 * ```
 * ./gradlew :core:data:jvmTest --rerun --tests '*HcOdontologiaE2ETest*' \
 *   -Psalud360.test.hc.odontologia=http://localhost:8888/HCPediatria/public_html/odontologia/public/index.php \
 *   -Psalud360.test.hc.odontologia.token=<token en claro del médico de prueba> \
 *   -Psalud360.test.hc.odontologia.token.admin=<token en claro de un administrador> \
 *   -Psalud360.test.hc.odontologia.dni=<DNI inventado del paciente de prueba>
 * ```
 */
class HcOdontologiaE2ETest {
    private val url = System.getProperty("salud360.test.hc.odontologia").orEmpty()
    private val token = System.getProperty("salud360.test.hc.odontologia.token").orEmpty()
    private val tokenAdmin = System.getProperty("salud360.test.hc.odontologia.token.admin").orEmpty()
    private val dni = System.getProperty("salud360.test.hc.odontologia.dni").orEmpty()
    private val dniOrtodoncia = System.getProperty("salud360.test.hc.odontologia.dni.ortodoncia").orEmpty()
    private val dniSinOrtodoncia = System.getProperty("salud360.test.hc.odontologia.dni.sin.ortodoncia").orEmpty()

    /**
     * Spec 105 (T9; RF-1 a RF-6, RF-20, RF-30 a RF-36): la historia con las consultas de ortodoncia y el bloque `ortodoncia`, por el
     * mismo camino que la app (vínculo por DNI → historia → base local → tarjetas), comparada con lo que entrega la API. Solo lee.
     *
     * Se saltea sola sin `.dni.ortodoncia`. **Solo contra la copia local** con la 105 (T1) y datos inventados: el médico de prueba
     * vinculado y con la licencia vigente; un paciente de su cartera con el DNI `.dni.ortodoncia` y, del médico, una consulta tipo 5,
     * una tipo 1 en curso y otra cerrada (además, para ver que no se listan, una tipo 1 de otro médico, una anulada y una tipo 2);
     * dos filas de historia médica (la API entrega la de menor id, RF-5), un examen clínico, **sin** examen intrabucal y cuotas
     * con montos negativos, cero y con decimales. Opcional, `.dni.sin.ortodoncia`: otro paciente de la cartera sin nada de
     * ortodoncia (todas las tarjetas «Sin datos cargados en la web»). El escenario de la T9 y su limpieza por id:
     *
     * ```
     * -- Preparar (hc_odontologia, ids 9909xx inventados; antes guardar users 3 y medico_licencias 1 para restaurarlos tal cual):
     * update users set medico_id_tobb=43, perfil=1 where id=3;
     * update medico_licencias set activo=1, fecha_expiracion_licencia='2027-12-31' where id=1;
     * insert into pacientes (id,nombre,apellido,dni,activo,…) values (990901,'Prueba','Ortodoncia E2E',99010591,1,…),
     *   (990902,'Prueba','Sin Ortodoncia E2E',99010592,1,…);
     * insert into medico_pacientes (id,medico_user_id,paciente_id,activo) values (990901,3,990901,1),(990902,3,990902,1);
     * insert into consultas (id,paciente_id,medico_id,tipo_consulta,activo,…) values (990911,990901,3,5,1,…),
     *   (990912,990901,3,1,2,…),(990913,990901,3,1,1,…),(990914,990901,2,1,1,…),(990915,990901,3,1,0,…),(990916,990901,3,2,1,…),
     *   (990917,990902,3,5,1,…);
     * insert into medical_histories (id,consulta_id,paciente_id,…) values (990921,990914,990901,…),(990922,990912,990901,…);
     * insert into examen_clinicos (id,paciente_id,…) values (990931,990901,…);
     * insert into plan_pagos (id,paciente_id,consulta_id,cuota,valor,fecha,pagado,…) values (990941,…,-250.50,…,1),
     *   (990942,…,15000.50,…),(990943,…,15000.50,…),(990944,…,0,…);
     * -- Limpiar (después de esta prueba y de HcOdontologiaEscrituraE2ETest.escribeDesdeUnaConsultaDeOrtodoncia):
     * delete from alerta_medica where paciente_id in (990901,990902);
     * delete from odontogramas where paciente_id in (990901,990902);
     * delete from plan_tratamiento where paciente_id in (990901,990902);
     * delete from plan_tratamiento_pagos where paciente_id in (990901,990902);
     * delete from radiografias where paciente_id in (990901,990902);
     * delete from medical_histories where id in (990921,990922); delete from examen_clinicos where id=990931;
     * delete from plan_pagos where id in (990941,990942,990943,990944);
     * delete from salud360_envios where clave like 'odo:e2e105%';
     * delete from consultas where paciente_id in (990901,990902);
     * delete from medico_pacientes where id in (990901,990902); delete from pacientes where id in (990901,990902);
     * -- + volver los AUTO_INCREMENT de esas tablas a los de antes, users 3 y medico_licencias 1 tal cual (con updated_at),
     * --   borrar los tokens de prueba de turnos por nombre (y su AUTO_INCREMENT) y las sesiones nuevas del caché de Laravel.
     * ```
     *
     * ```
     * ./gradlew :core:data:jvmTest --rerun --no-configuration-cache --tests '*HcOdontologiaE2ETest.leeLaOrtodoncia*' \
     *   -Psalud360.test.hc.odontologia=http://localhost:8888/HCPediatria/public_html/odontologia/public/index.php \
     *   -Psalud360.test.hc.odontologia.token=<token en claro del médico de prueba> \
     *   -Psalud360.test.hc.odontologia.dni.ortodoncia=<DNI inventado> -Psalud360.test.hc.odontologia.dni.sin.ortodoncia=<DNI inventado>
     * ```
     */
    @Test
    fun leeLaOrtodonciaComoLaApp() {
        if (url.isBlank() || token.isBlank() || dniOrtodoncia.isBlank()) {
            println("HcOdontologiaE2ETest: sin -Psalud360.test.hc.odontologia / .token / .dni.ortodoncia, no se corre la ortodoncia.")
            return
        }
        val archivo = File.createTempFile("salud360-odontologia-ortodoncia-e2e", ".db").also { it.delete() }
        val adjuntos = File.createTempFile("salud360-odontologia-ortodoncia-e2e-adjuntos", "").also { it.delete() }
        try {
            runBlocking {
                val db = createDatabase(DriverFactory(archivo.absolutePath))
                val hq = db.historiaClinicaQueries
                val cliente = HcApiClient(url, ODO).also { it.token = token }
                val api = OdontologiaApiRemota(cliente)
                val medico = TobbIds.medico(api.perfil().medicoIdTobb)
                val pacientes = PacientesHcRepository(
                    db, PacientesHcApis(mapOf(ODO to PacientesOdontologiaApi(api))), mapOf(ODO to "Odontología"),
                    estrategias = mapOf(ODO to EstrategiaCartera.POR_DNI),
                )
                val backend = OdontologiaBackend(db, cliente, pacientes)
                val repo = OdontologiaRepository(db, ArchivoStore(adjuntos.absolutePath), lecturaDeLaWeb = true, bajarDeLaWeb = { backend.bajarArchivo("", it) })

                val paciente = "p-e2e-odontologia-ortodoncia"
                db.pacientesQueries.upsertPaciente(Paciente(id = paciente, dni = dniOrtodoncia, nombre = "Prueba", apellido = "Ortodoncia E2E").toRow(ahoraMillis(), dirty = false))
                val ficha = assertIs<VinculoPorDni.Vinculado>(pacientes.vinculoPorDni(paciente, ODO), "el DNI de ortodoncia tiene una sola ficha").fichaId
                val web = api.historia(ficha)
                val bloque = assertNotNull(web.ortodoncia, "la copia local tiene que tener la 105 (bloque `ortodoncia`)")

                // RF-1: las consultas de los dos tipos, con su tipo; el escenario trae de cada una (y una de ortodoncia en curso).
                assertTrue(web.consultas.all { it.tipo == 1 || it.tipo == 5 }, "solo se listan los tipos 1 y 5: ${web.consultas.map { it.tipo }}")
                val deOrtodoncia = web.consultas.filter { it.tipo == 1 }
                assertTrue(deOrtodoncia.isNotEmpty() && web.consultas.any { it.tipo == 5 }, "el paciente de prueba tiene consultas de los dos tipos")
                assertTrue(deOrtodoncia.any { it.estado == "en_curso" } && deOrtodoncia.any { it.estado == "cerrada" }, "de ortodoncia, en curso y cerrada")

                // RF-20, D1: la app las guarda todas como consultas de la web y marca las de ortodoncia.
                val consultas = backend.traerConsultas(paciente, medico, forzar = true)
                assertEquals(web.consultas.map { IdsOdontologiaWeb.consulta(it.id) }.toSet(), consultas.map { it.id }.toSet())
                assertTrue(consultas.all { it.medicoId == medico })
                assertEquals(deOrtodoncia.map { IdsOdontologiaWeb.consulta(it.id) }.toSet(), backend.consultasDeOrtodoncia(paciente))
                val extras = db.pacientesQueries.extrasDePaciente(paciente, ODO).lista { it.toModel() }
                val lista = listaDeConsultasDeOdontologia(consultas, medico, extras)
                assertEquals(web.consultas.size, lista.size, "la lista tiene las de los dos tipos")
                lista.forEach { fila ->
                    val deLaWeb = web.consultas.single { IdsOdontologiaWeb.consulta(it.id) == fila.consulta.id }
                    assertEquals(deLaWeb.tipo == 1, ETIQUETA_ORTODONCIA in fila.etiquetas, "marca «Ortodoncia» de ${fila.consulta.id}")
                    assertEquals(deLaWeb.estado == "en_curso", ETIQUETA_EN_CURSO in fila.etiquetas, "marca «En curso» de ${fila.consulta.id}")
                }
                assertEquals(lista.sortedByDescending { it.consulta.fecha }.map { it.consulta.id }, lista.map { it.consulta.id }, "de la más reciente a la más antigua")

                // RF-2, RF-3, RF-30, RF-36: el bloque llegó; cada tarjeta muestra lo de la web o «Sin datos cargados en la web».
                assertTrue(backend.llegoElBloqueDeOrtodoncia(paciente))
                val secciones = listOf(bloque.historiaMedica, bloque.examenClinico, bloque.examenIntrabucal)
                assertTrue(secciones.any { it.sinCargar() } && secciones.any { !it.sinCargar() } && bloque.planPagos.isNotEmpty(), "el escenario tiene secciones con datos, sin cargar y cuotas")
                val orto = repo.observarOrtodoncia(paciente).first()

                val historia = tarjetaHistoriaMedica(orto)
                if (bloque.historiaMedica.sinCargar()) {
                    assertEquals(TarjetaDeOrtodoncia<HistoriaMedicaParaMostrar>(TextosOrtodoncia.SIN_DATOS_EN_LA_WEB, null), historia)
                } else {
                    assertEquals(IdsOdontologiaWeb.historiaMedica(ficha), orto.historiaMedica?.id)
                    val datos = assertNotNull(historia.datos)
                    assertNull(historia.aviso)
                    assertEquals(AFECCIONES_HISTORIA_MEDICA.map { bloque.historiaMedica.marcada(it.campo) }, datos.afecciones.map { it.marcada })
                    assertEquals(respuestaTratamiento(bloque.historiaMedica.texto(CAMPO_TRATAMIENTO_MEDICO)), datos.tratamiento, "RF-32b")
                    assertEquals(bloque.historiaMedica.texto(CAMPO_MEDICACION).orEmpty(), datos.medicacion)
                }
                listOf(
                    Triple(bloque.examenClinico, tarjetaExamenClinico(orto), GRUPOS_EXAMEN_CLINICO),
                    Triple(bloque.examenIntrabucal, tarjetaExamenIntrabucal(orto), GRUPOS_EXAMEN_INTRABUCAL),
                ).forEach { (json, tarjeta, grupos) ->
                    if (json.sinCargar()) {
                        assertEquals(TarjetaDeOrtodoncia<List<GrupoParaMostrar>>(TextosOrtodoncia.SIN_DATOS_EN_LA_WEB, null), tarjeta)
                    } else {
                        assertNull(tarjeta.aviso)
                        val datos = assertNotNull(tarjeta.datos)
                        assertEquals(grupos.map { g -> g.opciones.map { json.marcada(it.campo) } }, datos.map { g -> g.casillas.map { it.marcada } })
                    }
                }

                // RF-4, RF-34, RF-35: las cuotas en el orden de la web, con el valor con coma y su signo y «pagado».
                val cuotas = assertNotNull(tarjetaPlanDePagos(orto).datos)
                assertNull(tarjetaPlanDePagos(orto).aviso)
                assertEquals(bloque.planPagos.map { IdsOdontologiaWeb.cuota(it.id) }, cuotas.map { it.id })
                assertEquals(bloque.planPagos.map { it.valor.replace('.', ',') }, cuotas.map { it.valor })
                assertEquals(bloque.planPagos.map { it.pagado }, cuotas.map { it.pagado })
                assertTrue(cuotas.none { it.yaNoFigura })

                // RF-6, RF-56 de la 102: leer no escribe en la web ni deja nada pendiente en el dispositivo.
                assertEquals(web, api.historia(ficha), "la lectura no cambió la historia de la web")
                assertEquals(emptyList(), hq.consultasDePacienteTodas(paciente).lista { it }.filter { it.dirty != 0L }.map { it.id })
                assertEquals(emptyList(), hq.registrosDePacienteTodos(paciente, ODO).lista { it }.filter { it.dirty != 0L }.map { it.id })
                assertTrue(db.pacientesQueries.extrasDePaciente(paciente, ODO).lista { it }.all { it.dirty == 0L })

                // RF-3, RF-36: un paciente sin nada de ortodoncia: el bloque llega con todo «sin cargar» y sin cuotas.
                if (dniSinOrtodoncia.isBlank()) {
                    println("HcOdontologiaE2ETest: sin -Psalud360.test.hc.odontologia.dni.sin.ortodoncia, no se prueba el paciente sin ortodoncia.")
                    return@runBlocking
                }
                val otro = "p-e2e-odontologia-sin-ortodoncia"
                db.pacientesQueries.upsertPaciente(Paciente(id = otro, dni = dniSinOrtodoncia, nombre = "Prueba", apellido = "Sin Ortodoncia E2E").toRow(ahoraMillis(), dirty = false))
                val otraFicha = assertIs<VinculoPorDni.Vinculado>(pacientes.vinculoPorDni(otro, ODO)).fichaId
                val sinNada = assertNotNull(api.historia(otraFicha).ortodoncia)
                assertTrue(listOf(sinNada.historiaMedica, sinNada.examenClinico, sinNada.examenIntrabucal).all { it.sinCargar() } && sinNada.planPagos.isEmpty())
                backend.traerConsultas(otro, medico, forzar = true)
                val vacio = repo.observarOrtodoncia(otro).first()
                assertTrue(vacio.llegoElBloque)
                listOf(tarjetaHistoriaMedica(vacio), tarjetaExamenClinico(vacio), tarjetaExamenIntrabucal(vacio), tarjetaPlanDePagos(vacio)).forEach {
                    assertEquals(TextosOrtodoncia.SIN_DATOS_EN_LA_WEB, it.aviso)
                    assertNull(it.datos)
                }
            }
        } finally {
            archivo.delete()
            adjuntos.deleteRecursively()
        }
    }

    private fun JsonObject.sinCargar(): Boolean = this["sin_cargar"]?.jsonPrimitive?.booleanOrNull == true
    private fun JsonObject.marcada(campo: String): Boolean = this[campo]?.jsonPrimitive?.booleanOrNull == true
    private fun JsonObject.texto(campo: String): String? = (this[campo] as? JsonPrimitive)?.contentOrNull

    @Test
    fun recorreLaHcDeOdontologiaComoLaApp() {
        if (url.isBlank() || token.isBlank() || dni.isBlank()) {
            println("HcOdontologiaE2ETest: sin -Psalud360.test.hc.odontologia / .token / .dni, no se corre.")
            return
        }
        val archivo = File.createTempFile("salud360-odontologia-e2e", ".db").also { it.delete() }
        val adjuntos = File.createTempFile("salud360-odontologia-e2e-adjuntos", "").also { it.delete() }
        try {
            runBlocking {
                val db = createDatabase(DriverFactory(archivo.absolutePath))
                val cliente = HcApiClient(url, ODO).also { it.token = token }
                val api = OdontologiaApiRemota(cliente)

                // RF-8: el perfil dice quién es el médico (su número de turnos) y trae su licencia.
                val perfil = api.perfil()
                assertTrue(perfil.medicoIdTobb > 0, "el médico de prueba tiene que estar vinculado en la web")
                assertNotNull(perfil.licencia, "el perfil trae la licencia de odontología")
                val medico = TobbIds.medico(perfil.medicoIdTobb)

                // RF-9: la cartera, paginada.
                val pagina = api.pagina(0, 300)
                assertTrue(pagina.fichas.isNotEmpty(), "el médico de prueba tiene pacientes en su cartera")

                // RF-22: un paciente de la app con el DNI de prueba se vincula con su ficha, que es de la cartera.
                val paciente = "p-e2e-odontologia"
                db.pacientesQueries.upsertPaciente(Paciente(id = paciente, dni = dni, nombre = "Prueba", apellido = "E2E").toRow(ahoraMillis(), dirty = false))
                val pacientes = PacientesHcRepository(
                    db, PacientesHcApis(mapOf(ODO to PacientesOdontologiaApi(api))), mapOf(ODO to "Odontología"),
                    estrategias = mapOf(ODO to EstrategiaCartera.POR_DNI),
                )
                val vinculo = assertIs<VinculoPorDni.Vinculado>(pacientes.vinculoPorDni(paciente, ODO), "el DNI de prueba tiene una sola ficha")
                assertTrue(pagina.fichas.any { it.id == vinculo.fichaId }, "la ficha vinculada es de la cartera")

                // RF-10: la historia en un pedido, guardada sin pendientes de envío (RF-56) y con ids propios (RF-55).
                val backend = OdontologiaBackend(db, cliente, pacientes)
                val consultas = backend.traerConsultas(paciente, medico)
                assertTrue(consultas.all { esDeLaWebOdontologia(it.id) && it.medicoId == medico })
                val hq = db.historiaClinicaQueries
                assertEquals(emptyList(), hq.consultasDePacienteTodas(paciente).lista { it }.filter { it.dirty != 0L }.map { it.id })
                assertEquals(emptyList(), hq.registrosDePacienteTodos(paciente, ODO).lista { it }.filter { it.dirty != 0L }.map { it.id })

                // RF-11: el archivo de una radiografía, bajado y guardado en el dispositivo como al mostrarla.
                val repo = OdontologiaRepository(db, ArchivoStore(adjuntos.absolutePath), lecturaDeLaWeb = true, bajarDeLaWeb = { backend.bajarArchivo("", it) })
                val radiografia = repo.radiografias(paciente).firstOrNull()
                assertNotNull(radiografia, "el paciente de prueba tiene que tener una radiografía en la web")
                val traido = assertIs<ArchivoTraido.Listo>(repo.archivoDeRadiografia(radiografia))
                assertTrue(traido.bytes.isNotEmpty() && traido.guardado)

                // RF-35, RF-36: con el token del administrador, leer y guardar la licencia del médico, y dejarla como estaba.
                if (tokenAdmin.isBlank()) {
                    println("HcOdontologiaE2ETest: sin -Psalud360.test.hc.odontologia.token.admin, no se prueban las licencias.")
                    return@runBlocking
                }
                db.authQueries.upsertMedico(Medico(medico, "u-e2e", "Prueba", "Odontología", especialidadesHc = listOf(ODO)).toRow(ahoraMillis()))
                val comoAdmin = OdontologiaBackend(db, HcApiClient(url, ODO).also { it.token = tokenAdmin }, pacientes)
                val admin = AdminRepository(db, ApiClient("http://localhost:1"), mapOf(ODO to comoAdmin))
                val original = assertIs<LicenciaOdontologiaDelPanel.ConLicencia>(admin.licenciasDeOdontologia().getOrThrow().single { it.medicoId == medico })
                val licenciasAntes = db.authQueries.licencias().lista { it }
                try {
                    val cambiada = original.licencia.copy(importe = original.licencia.importe + 1)
                    val quedo = admin.guardarLicenciaDeOdontologia(cambiada).getOrThrow()
                    assertEquals(cambiada.importe, quedo.licencia.importe, "la web devuelve lo que quedó")
                    val releida = admin.licenciasDeOdontologia().getOrThrow().single { it.medicoId == medico }
                    assertEquals(cambiada.importe, (releida as LicenciaOdontologiaDelPanel.ConLicencia).licencia.importe)
                } finally {
                    // La licencia decide si el médico entra: siempre se deja como estaba.
                    admin.guardarLicenciaDeOdontologia(original.licencia).getOrThrow()
                }
                val restaurada = admin.licenciasDeOdontologia().getOrThrow().single { it.medicoId == medico }
                assertEquals(original.licencia, (restaurada as LicenciaOdontologiaDelPanel.ConLicencia).licencia)
                assertEquals(licenciasAntes, db.authQueries.licencias().lista { it }, "la tabla `licencia` del dispositivo no se toca (D5)")
            }
        } finally {
            archivo.delete()
            adjuntos.deleteRecursively()
        }
    }

    private companion object {
        const val ODO = "odontologia"
    }
}
