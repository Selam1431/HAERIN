package org.yearup.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import jakarta.persistence.EntityManager;
import org.yearup.models.Profile;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
class ProfileRepositoryTest
{
    @Autowired
    private ProfileRepository profileRepository;

    @Autowired
    private EntityManager entityManager;

    private int userId;
    private int secondUserId;

    @BeforeEach
    void setUp()
    {
        // Create two users for profile testing
        entityManager.createNativeQuery("""
                INSERT INTO users
                (username, hashed_password, role)
                VALUES ('profilecustomer1', 'test-password', 'ROLE_USER')
                """).executeUpdate();

        entityManager.createNativeQuery("""
                INSERT INTO users
                (username, hashed_password, role)
                VALUES ('profilecustomer2', 'test-password', 'ROLE_USER')
                """).executeUpdate();

        // Retrieve the generated user IDs
        userId = ((Number) entityManager.createNativeQuery("""
                SELECT user_id FROM users
                WHERE username = 'profilecustomer1'
                """).getSingleResult()).intValue();

        secondUserId = ((Number) entityManager.createNativeQuery("""
                SELECT user_id FROM users
                WHERE username = 'profilecustomer2'
                """).getSingleResult()).intValue();

        // Create the first customer's profile
        Profile profile = new Profile(
                userId,
                "Alex",
                "Morgan",
                "2061234567",
                "alex@example.com",
                "123 Main Street",
                "Seattle",
                "WA",
                "98101"
        );

        profileRepository.save(profile);

        // Create the second customer's profile
        Profile secondProfile = new Profile(
                secondUserId,
                "Sarah",
                "Smith",
                "4251234567",
                "sarah@example.com",
                "456 Main Street",
                "Bellevue",
                "WA",
                "98004"
        );

        profileRepository.save(secondProfile);

        flushAndClear();
    }

    // Force database synchronization and clear cached entities
    private void flushAndClear()
    {
        entityManager.flush();
        entityManager.clear();
    }

    // Test 1: Retrieve an existing profile
    @Test
    void shouldFindProfileByUserId()
    {
        Optional<Profile> result =
                profileRepository.findById(userId);

        assertTrue(result.isPresent());

        Profile profile = result.orElseThrow();

        assertEquals(userId, profile.getUserId());
        assertEquals("Alex", profile.getFirstName());
        assertEquals("Morgan", profile.getLastName());
        assertEquals("alex@example.com", profile.getEmail());
        assertEquals("Seattle", profile.getCity());
    }

    // Test 2: Return empty when a profile does not exist
    @Test
    void shouldReturnEmptyForNonexistentProfile()
    {
        Optional<Profile> result =
                profileRepository.findById(999999);

        assertTrue(result.isEmpty());
    }

    // Test 3: Create an empty profile during registration
    @Test
    void shouldCreateEmptyProfile()
    {
        entityManager.createNativeQuery("""
                INSERT INTO users
                (username, hashed_password, role)
                VALUES ('newcustomer', 'test-password', 'ROLE_USER')
                """).executeUpdate();

        int newUserId = ((Number) entityManager.createNativeQuery("""
                SELECT user_id FROM users
                WHERE username = 'newcustomer'
                """).getSingleResult()).intValue();

        Profile profile = new Profile();
        profile.setUserId(newUserId);

        profileRepository.save(profile);

        flushAndClear();

        Profile savedProfile = profileRepository
                .findById(newUserId)
                .orElseThrow();

        assertEquals(newUserId, savedProfile.getUserId());
        assertEquals("", savedProfile.getFirstName());
        assertEquals("", savedProfile.getLastName());
        assertEquals("", savedProfile.getEmail());
        assertEquals("", savedProfile.getPhone());
        assertEquals("", savedProfile.getAddress());
        assertEquals("", savedProfile.getCity());
        assertEquals("", savedProfile.getState());
        assertEquals("", savedProfile.getZip());
    }

    // Test 4: Verify Hibernate dirty checking persists changes
    @Test
    void shouldPersistProfileChangesWithoutExplicitSave()
    {
        Profile profile = profileRepository
                .findById(userId)
                .orElseThrow();

        profile.setFirstName("Alexander");
        profile.setEmail("alexander@example.com");
        profile.setCity("Redmond");

        // No explicit repository.save() call
        flushAndClear();

        Profile updatedProfile = profileRepository
                .findById(userId)
                .orElseThrow();

        assertEquals(userId, updatedProfile.getUserId());
        assertEquals("Alexander", updatedProfile.getFirstName());
        assertEquals("alexander@example.com",
                updatedProfile.getEmail());
        assertEquals("Redmond", updatedProfile.getCity());
    }

    // Test 5: Updating one profile must not affect another
    @Test
    void shouldNotModifyAnotherCustomersProfile()
    {
        Profile firstProfile = profileRepository
                .findById(userId)
                .orElseThrow();

        firstProfile.setFirstName("Alexander");
        firstProfile.setCity("Redmond");

        flushAndClear();

        Profile secondProfile = profileRepository
                .findById(secondUserId)
                .orElseThrow();

        assertEquals(secondUserId, secondProfile.getUserId());
        assertEquals("Sarah", secondProfile.getFirstName());
        assertEquals("Smith", secondProfile.getLastName());
        assertEquals("sarah@example.com",
                secondProfile.getEmail());
        assertEquals("Bellevue", secondProfile.getCity());
    }
}