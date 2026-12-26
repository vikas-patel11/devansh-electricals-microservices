package com.devanshelectricals.rental.controller;

import org.springframework.security.core.context.SecurityContextHolder;

/** The signed-in admin's email (JWT subject), recorded on payments for an audit trail. */
final class Actor {

    private Actor() {
    }

    static String current() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null ? auth.getName() : "system";
    }
}
