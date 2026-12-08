package com.kovan.shop.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Province (il). Fixed data loaded by migration; the id is the licence plate code. */
@Entity
@Table(name = "cities")
public class City {

    @Id
    private Short id;

    @Column(nullable = false, unique = true, length = 50)
    private String name;

    protected City() {}

    public Short getId() {
        return id;
    }

    public String getName() {
        return name;
    }
}
