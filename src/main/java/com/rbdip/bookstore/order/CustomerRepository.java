package com.rbdip.bookstore.order;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface CustomerRepository extends JpaRepository<Customer, Long> {

    @Modifying
    @Query(value = """
            INSERT INTO customers (first_name, last_name, address, phone)
            VALUES (:first, :last, :address, :phone)
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    void insertIfAbsent(String first, String last, String address, String phone);

    Customer findByFirstNameAndLastNameAndAddressAndPhone(String first, String last, String address, String phone);
}
