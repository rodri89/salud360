package com.salud360.features.admin

import com.salud360.core.data.admin.CambiosSinGuardar
import com.salud360.core.data.files.ArchivoStore
import com.salud360.core.data.repos.EdicionDeConsultorios
import com.salud360.core.data.repos.FotoDelMedico
import com.salud360.core.data.repos.EstiloDeConsultorios
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** @param especialidadesHc códigos y nombres de las historias clínicas compiladas en la app. */
fun adminFeatureModule(especialidadesHc: List<Pair<String, String>>) = module {
    // Spec 010: el editor del consultorio (datos, estilo e ícono), si la plataforma aporta `ArchivoStore` (lo necesita `EstiloDeConsultorios`).
    viewModel {
        AdminViewModel(
            get(), get(), get(), get(), especialidadesHc,
            estilos = getOrNull<ArchivoStore>()?.let { get<EstiloDeConsultorios>() },
            cambiosSinGuardar = getOrNull<CambiosSinGuardar>(),
            edicion = getOrNull<ArchivoStore>()?.let { get<EdicionDeConsultorios>() },
            // Spec 013: la foto del médico no guarda nada en disco (solo la versión, en la base): no depende de `ArchivoStore`.
            fotoDelMedico = get<FotoDelMedico>(),
        )
    }
    viewModel { PerfilesHcViewModel(get(), get(), get()) }
}
