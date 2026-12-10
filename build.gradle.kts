plugins {
    alias(libs.plugins.velocityPlugin)
}

repositories {
    mavenCentral()
}

velocityPlugin {
    velocity(libs.platform.velocity)
    jarName = "Zihou-${project.version}"
}

tests {
    junit(libs.junit.bom)
}

dependencies {
    testImplementation(libs.junit.jupiter)
}
