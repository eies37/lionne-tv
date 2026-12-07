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

rootProject.name = "lionne-tv"

// Application : assemble les modules ci-dessous.
include(":app")

// Socle partagé.
include(":core:model")        // Kotlin pur : entités et contrat ContentSource
include(":core:data")         // Kotlin pur : registre de sources, catalogue, zapping, reprise
include(":core:storage")      // Android : favoris et positions de lecture
include(":core:playback")     // Android : lecteur Media3 (HLS, DASH, MP4)
include(":core:designsystem") // Android : thème, marque, composants TV (dont Clairine V4)
include(":core:apps")         // Android : applications installées, jeux, manettes, mode lanceur
include(":core:assistant")    // Kotlin pur : Claire, l'assistante (compréhension des demandes)

// Sources de contenu interchangeables : un module par format.
include(":source:jsoncatalog") // catalogue JSON (direct + VOD)
include(":source:m3u")         // listes IPTV M3U / M3U8
include(":source:xmltv")       // guide des programmes XMLTV

// Écrans.
include(":feature:home")
include(":feature:player")
include(":feature:settings")
include(":feature:hub")       // interface Clairine V4
include(":feature:gamingbrowser") // navigateur intégré du Gaming Hub (cloud gaming)

// Application Android compagnon : télécommande + microphone.
include(":mobile")

// Clairine sur téléphone et tablette : l'interface V4 au doigt, et mode lanceur (écran d'accueil Android).
include(":phone")
