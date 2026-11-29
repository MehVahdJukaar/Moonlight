plugins {
    id("com.possible-triangle.fabric")
}

fabric {
    dependOn(project(":common"))
    accessWidener(project(":common"))
}

val cloth_version: String by extra
val cca_version: String by extra
val codecui_version: String by extra
val sable_companion_version: String by extra
dependencies {

    modImplementation("net.mehvahdjukaar:codecui-fabric:${codecui_version}")
    include("net.mehvahdjukaar:codecui-fabric:${codecui_version}")

    modCompileOnly("curse.maven:irisshaders-455508:5789255")
//    modCompileOnly("pebjebs.mapatlases:map_atlases-fabric:1.21-7.0.1") { isTransitive = false } //NOTE: it's not being imported, using curse.maven as an alternative
    modCompileOnly("curse.maven:map-atlases-436298:8981423") // v7.0.1
    modCompileOnly("curse.maven:modernfix-790626:4599353")
    modCompileOnly("curse.maven:quark-243121:7640331")
    modImplementation("dev.ryanhcode.sable-companion:sable-companion-fabric-1.21.1:[${sable_companion_version},)")
    include("dev.ryanhcode.sable-companion:sable-companion-fabric-1.21.1:[${sable_companion_version},)")

    modCompileOnly("me.shedaniel.cloth:cloth-config-fabric:${cloth_version}")
    modCompileOnly("curse.maven:yacl-667299:5424169")
    modImplementation("curse.maven:modmenu-308702:7808443")
    //modCompileOnly("curse.maven:super-better-grass-911433:4744836")
    //modImplementation ("curse.maven:supplementaries-412082:4987505")
    // modRuntimeOnly("net.mehvahdjukaar:supplementaries-fabric:1.20-2.7.17")
    modCompileOnly ("dev.onyxstudios.cardinal-components-api:cardinal-components-base:${cca_version}")
    modCompileOnly ("dev.onyxstudios.cardinal-components-api:cardinal-components-item:${cca_version}")
    modCompileOnly ("dev.onyxstudios.cardinal-components-api:cardinal-components-entity:${cca_version}")

}
