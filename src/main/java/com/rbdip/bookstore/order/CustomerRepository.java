package com.rbdip.bookstore.order;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface CustomerRepository extends JpaRepository<Customer, Long> {

    @Modifying
    @Query(value = """
            INSERT INTO customers (full_name, address, phone)
            VALUES (:name, :address, :phone)
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    void insertIfAbsent(String name, String address, String phone);

    Customer findByFullNameAndAddressAndPhone(String name, String address, String phone);
}
