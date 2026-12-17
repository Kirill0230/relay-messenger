plugins {
    `java-library`
    kotlin("jvm")
    id("com.google.protobuf")
}

dependencies {
    api("io.grpc:grpc-protobuf:1.68.1")
    api("io.grpc:grpc-stub:1.68.1")
    compileOnly("org.apache.tomcat:annotations-api:6.0.53")
}

protobuf {
    protoc { artifact = "com.google.protobuf:protoc:3.25.5" }
    plugins {
        create("grpc") { artifact = "io.grpc:protoc-gen-grpc-java:1.68.1" }
    }
    generateProtoTasks {
        all().configureEach { plugins { create("grpc") } }
    }
}

ktlint {
    filter { exclude("**/generated/**") }
}
