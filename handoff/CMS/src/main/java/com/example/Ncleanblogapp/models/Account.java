package com.example.Ncleanblogapp.models;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.*;

@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name="account")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotEmpty(message = "{Empty.Account.Email}")
    @Email(message = "{Invalid.Account.Email}")
    private String email;

    @NotEmpty(message = "{Empty.Account.Password}")
    @Size(min = 2, max = 120, message = "{Size.Account.Password}")
    private String password;

    @NotEmpty(message = "{Empty.Account.FirstName}")
    @Size(min = 2, max = 25, message = "{Size.Account.FirstName}")
    @Pattern(regexp = "^[\\p{L} .'-]*$", message = "{Input.Contain.OnlyLetter}")
    private String firstName;
    @Size(max = 25, message = "{Size.Account.LastName}")
    @Pattern(regexp = "^[\\p{L} .'-]*$", message = "{Input.Contain.OnlyLetter}")
    private String lastName;

    // text do nieograniczonej ilości znaków
    @Column(columnDefinition = "TEXT")
    private String accountBio;

    // Creating relationship to POST
    @OneToMany(mappedBy = "account")
    private List<Post> posts;

    // Email authentication
    private boolean isEnabled = true;
    // Create relationship many to many becouse one account can have multiple
    // authorithies
    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(name = "account_authority", joinColumns = {
    @JoinColumn(name = "account_id", referencedColumnName = "id") }, inverseJoinColumns = {
    @JoinColumn(name = "authority_name", referencedColumnName = "name") })
    private Set<Authority> authorities = new HashSet<>();

    @Override
    public String toString() {
        return "Account{" +
                ", firstName='" + firstName + "'" +
                ", lastName='" + lastName + "'" +
                ", email='" + email + "'" +
                ", authorities=" + authorities +
                "}";
    }

}


