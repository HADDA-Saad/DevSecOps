package com.issec.order.controller;

import feign.FeignException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Traduit les erreurs des appels Feign en réponses HTTP compréhensibles pour le client. */
@RestControllerAdvice
public class FeignErrorHandler {

    @ExceptionHandler(FeignException.NotFound.class)
    public ProblemDetail notFound(FeignException.NotFound e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Ressource introuvable dans un service distant");
    }

    /** Service distant injoignable ou en erreur : 502 Bad Gateway. */
    @ExceptionHandler(FeignException.class)
    public ProblemDetail downstreamError(FeignException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY,
                "Erreur lors de l'appel à un service distant (HTTP " + e.status() + ")");
    }
}
