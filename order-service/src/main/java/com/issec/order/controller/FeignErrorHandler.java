package com.issec.order.controller;

import feign.FeignException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@lombok.extern.slf4j.Slf4j
@RestControllerAdvice
public class FeignErrorHandler {

    @ExceptionHandler(FeignException.NotFound.class)
    public ProblemDetail notFound(FeignException.NotFound e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Ressource introuvable dans un service distant");
    }

    @ExceptionHandler(FeignException.class)
    public ProblemDetail downstreamError(FeignException e) {
        if (e.status() == 401 || e.status() == 403) {
            log.warn("Appel refusé par {} (HTTP {})", java.net.URI.create(e.request().url()).getHost(), e.status());
        }
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY,
                "Erreur lors de l'appel à un service distant (HTTP " + e.status() + ")");
    }
}
