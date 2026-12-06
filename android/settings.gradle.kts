// ViralCut AI — Android (cliente híbrido del backend Node.js/Express).
// La app NO analiza video por sí sola: envía el trabajo al servidor
// ViralCut AI (Render) y edita/exporta en local con Media3.
// Sin URL de servidor configurada, las funciones de IA no están disponibles
// y la app lo dice claro: nunca muestra clips ni puntajes simulados.
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "ViralCut AI"
include(":app")
