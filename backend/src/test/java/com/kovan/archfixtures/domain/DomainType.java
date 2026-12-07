package com.kovan.archfixtures.domain;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kovan.archfixtures.application.ApplicationType;
import org.springframework.data.repository.Repository;
import org.springframework.web.bind.annotation.RestController;

/** Violations: domain uses application, Jackson 2; a repository and a controller in the wrong layer. */
public class DomainType {
    ApplicationType service;
    ObjectMapper jackson2;

    interface MisplacedRepository extends Repository<DomainType, Long> {}

    @RestController
    static class MisplacedController {}
}
