package com.salud360.app

import com.salud360.core.data.AppConfig
import com.salud360.core.data.dataModule
import com.salud360.core.database.Salud360Db
import com.salud360.core.data.repos.OdontologiaRepository
import com.salud360.core.model.especialidad.CatalogoHc
import com.salud360.core.model.especialidad.CatalogosHc
import com.salud360.core.model.especialidad.CodigosHc
import com.salud360.especialidades.cardiologia.cardiologiaContribution
import com.salud360.especialidades.clinica.catalogoHcGeneral
import com.salud360.especialidades.clinica.hcGeneralContribution
import com.salud360.especialidades.desarrolloinfantil.desarrolloInfantilContribution
import com.salud360.especialidades.endocrinologia.endocrinologiaContribution
import com.salud360.especialidades.gineco.ginecoContribution
import com.salud360.especialidades.hematologia.hematologiaContribution
import com.salud360.especialidades.odontologia.catalogoHcOdontologia
import com.salud360.especialidades.odontologia.odontologiaContribution
import com.salud360.especialidades.pediatria.pediatriaContribution
import com.salud360.features.admin.adminFeatureModule
import com.salud360.features.auth.authFeatureModule
import com.salud360.features.hc.EspecialidadContribution
import com.salud360.features.hc.hcFeatureModule
import com.salud360.features.pacientes.pacientesFeatureModule
import com.salud360.features.turnos.turnosFeatureModule
import org.koin.core.KoinApplication
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.dsl.module

/** Todas las historias clínicas compiladas en la app. Para agregar una especialidad, sumarla acá. */
val especialidades: List<EspecialidadContribution> = listOf(
    hcGeneralContribution, pediatriaContribution, ginecoContribution,
    cardiologiaContribution, endocrinologiaContribution, hematologiaContribution, desarrolloInfantilContribution,
    odontologiaContribution,
)

/**
 * Arma la configuración del entorno con el que se compiló la app ([Entornos], generado por Gradle a partir de
 * `gradle.properties`: `-Pentorno=dev|release`). En dev las URLs traen `{host}`, que se reemplaza por el host
 * desde el que cada plataforma llega al MAMP de la Mac (`localhost`, `10.0.2.2` en el emulador Android, o el
 * `-PdevHost` indicado para un teléfono físico).
 */
fun configEntorno(hostLocal: String): AppConfig {
    val host = Entornos.DEV_HOST.ifBlank { hostLocal }
    fun url(u: String) = u.replace("{host}", host).trimEnd('/')
    return AppConfig(
        entorno = Entornos.ENTORNO,
        turnosUrl = url(Entornos.TURNOS_URL),
        hcUrls = Entornos.HC_URLS.mapValues { url(it.value) },
    )
}

/**
 * Catálogo de la HC general, para la HC del médico; y el de cada HC con perfiles, para el administrador de perfiles (spec 106:
 * envuelto, Koin borra los genéricos).
 */
private val catalogoModule = module {
    single<CatalogoHc> { catalogoHcGeneral }
    single { CatalogosHc(mapOf(CodigosHc.GENERAL to catalogoHcGeneral, OdontologiaRepository.ESPECIALIDAD to catalogoHcOdontologia)) }
}

fun iniciarKoin(db: Salud360Db, modulosPlataforma: List<Module>, config: AppConfig): KoinApplication = startKoin {
    // Código de HC → nombre visible: para el administrador y para nombrar la HC en los motivos de la cartera.
    val nombresHc = especialidades.map { it.definicion.codigo to it.definicion.nombre }
    modules(
        modulosPlataforma +
            dataModule(db, config, nombresHc.toMap()) + catalogoModule +
            authFeatureModule + pacientesFeatureModule + turnosFeatureModule +
            hcFeatureModule(especialidades) +
            adminFeatureModule(nombresHc),
    )
}
