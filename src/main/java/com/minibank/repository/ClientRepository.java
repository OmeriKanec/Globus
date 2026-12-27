package com.minibank.repository;

import com.minibank.entity.Client;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

public interface ClientRepository extends JpaRepository<Client, Long> {

    @Transactional(readOnly = true)
    boolean existsByEmail(String email);

    @Transactional(readOnly = true)
    @Query("select distinct c from Client c left join fetch c.accounts order by c.id")
    List<Client> findAllWithAccounts();
}
