package com.skillquest.sandbox.domain;

public enum SubmissionStatus {
    PENDING,   // recue, en file d'attente
    RUNNING,   // en cours d'execution dans la sandbox
    PASSED,    // tous les tests reussis
    FAILED,    // au moins un test echoue
    ERROR      // la sandbox n'a pas pu s'executer (Docker indisponible...)
}
