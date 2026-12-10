package com.maniayya.wms.user.entity;

/** ADMIN includes MANAGER, MANAGER includes OPERATOR (see SecurityConfig). */
public enum Role {
    ADMIN,
    MANAGER,
    OPERATOR
}
