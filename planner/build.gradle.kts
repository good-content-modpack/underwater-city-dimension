plugins { java }
java { toolchain.languageVersion.set(JavaLanguageVersion.of(17)) }
val plannerSafetyUnits by tasks.registering(JavaExec::class) {
    dependsOn(tasks.testClasses)
    classpath=sourceSets.test.get().runtimeClasspath
    mainClass.set("com.goodcontent.underwatercity.planning.MetropolisPlannerSafetyTest")
}
val contracts by tasks.registering(JavaExec::class) {
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("com.goodcontent.underwatercity.planning.PlannerContracts")
}
val metropolisContracts by tasks.registering(JavaExec::class) {
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("com.goodcontent.underwatercity.planning.MetropolisContracts")
    maxHeapSize = "1g"
}
val fluidInterfaceContracts by tasks.registering(JavaExec::class) {
    dependsOn(tasks.testClasses)
    classpath=sourceSets.test.get().runtimeClasspath
    mainClass.set("com.goodcontent.underwatercity.planning.FluidInterfaceContracts")
    maxHeapSize="256m"
}
val hullContracts by tasks.registering(JavaExec::class) {
    dependsOn(tasks.testClasses)
    classpath=sourceSets.test.get().runtimeClasspath
    mainClass.set("com.goodcontent.underwatercity.planning.HullContracts")
    maxHeapSize="512m"
}
val metropolisJourneyContracts by tasks.registering(JavaExec::class) {
    dependsOn(tasks.testClasses)
    classpath=sourceSets.test.get().runtimeClasspath
    mainClass.set("com.goodcontent.underwatercity.planning.MetropolisJourneyContracts")
    maxHeapSize="256m"
}
val metropolisSupportContracts by tasks.registering(JavaExec::class) {
    dependsOn(tasks.testClasses)
    classpath=sourceSets.test.get().runtimeClasspath
    mainClass.set("com.goodcontent.underwatercity.planning.MetropolisSupportContracts")
    maxHeapSize="512m"
    jvmArgs("-XX:ActiveProcessorCount=2")
}
tasks.check { dependsOn(contracts, metropolisContracts, fluidInterfaceContracts, hullContracts, metropolisJourneyContracts, metropolisSupportContracts, plannerSafetyUnits) }
