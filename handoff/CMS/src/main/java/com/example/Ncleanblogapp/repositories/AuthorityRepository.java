package com.example.Ncleanblogapp.repositories;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.example.Ncleanblogapp.models.Authority;
import java.util.List;





@Repository
public interface AuthorityRepository extends JpaRepository<Authority, String> {

}
