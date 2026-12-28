package com.skillquest.sandbox.domain;

/**
 * Langages acceptes. Chacun s'execute dans une image Docker officielle et legere.
 * (Pre-telecharger les images : voir README, sinon le 1er test depasse le timeout.)
 */
public enum ProgrammingLanguage {

    // "java Main.java" compile et lance un fichier source unique (Java 11+)
    JAVA("eclipse-temurin:17-jdk-alpine", "Main.java", "java /code/Main.java"),
    PYTHON("python:3.12-alpine", "main.py", "python3 /code/main.py"),
    JAVASCRIPT("node:20-alpine", "main.js", "node /code/main.js");

    private final String dockerImage;
    private final String fileName;
    private final String runCommand;

    ProgrammingLanguage(String dockerImage, String fileName, String runCommand) {
        this.dockerImage = dockerImage;
        this.fileName = fileName;
        this.runCommand = runCommand;
    }

    public String getDockerImage() { return dockerImage; }
    public String getFileName() { return fileName; }
    public String getRunCommand() { return runCommand; }
}
