import org.gradle.api.artifacts.dsl.LockMode

// Bounded host buildscript experiment; no application or test dependency constraints.
buildscript {
    dependencies {
        constraints {
            add("classpath", "com.google.guava:guava:33.8.0-jre") {
                version { strictly("33.8.0-jre") }
                because("Evaluate verified upstream deserialization remediation in root build tools")
            }
            add("classpath", "org.apache.commons:commons-lang3:3.18.0") {
                version { strictly("3.18.0") }
                because("Evaluate verified scoped host-tool advisory remediation")
            }
            add("classpath", "org.bouncycastle:bcpkix-jdk18on:1.87") {
                version { strictly("1.85") }
                because("Evaluate verified scoped host-tool advisory remediation")
            }
            add("classpath", "org.bouncycastle:bcprov-jdk18on:1.85") {
                version { strictly("1.85") }
                because("Evaluate verified scoped host-tool advisory remediation")
            }
            add("classpath", "org.bouncycastle:bcutil-jdk18on:1.85") {
                version { strictly("1.85") }
                because("Evaluate verified scoped host-tool advisory remediation")
            }
            add("classpath", "org.apache.httpcomponents:httpclient:4.5.14") {
                version { strictly("4.5.14") }
                because("Evaluate verified scoped host-tool advisory remediation")
            }
            add("classpath", "org.apache.httpcomponents:httpmime:4.5.14") {
                version { strictly("4.5.14") }
                because("Evaluate verified scoped host-tool advisory remediation")
            }
            add("classpath", "org.bitbucket.b_c:jose4j:0.9.6") {
                version { strictly("0.9.6") }
                because("Evaluate verified scoped host-tool advisory remediation")
            }
            add("classpath", "org.jdom:jdom2:2.0.6.1") {
                version { strictly("2.0.6.1") }
                because("Evaluate verified scoped host-tool advisory remediation")
            }
        }
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.protobuf) apply false
}

allprojects {
    dependencyLocking {
        lockAllConfigurations()
        lockMode.set(LockMode.STRICT)
    }
}
