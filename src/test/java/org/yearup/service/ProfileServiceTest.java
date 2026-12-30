package org.yearup.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.models.Profile;
import org.yearup.models.dto.UpdateProfileDto;
import org.yearup.repository.ProfileRepository;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProfileServiceTest
{
    @Mock
    private ProfileRepository profileRepository;

    @InjectMocks
    private ProfileService profileService;

    private Profile existingProfile;
    private UpdateProfileDto updateDto;

    @BeforeEach
    void setUp()
    {
        existingProfile = new Profile(
                1,
                "Alex",
                "Morgan",
                "2061234567",
                "alex@example.com",
                "123 Main Street",
                "Seattle",
                "WA",
                "98101"
        );

        updateDto = new UpdateProfileDto();

        updateDto.setFirstName("Alexander");
        updateDto.setLastName("Johnson");
        updateDto.setPhone("4251234567");
        updateDto.setEmail("alexander@example.com");
        updateDto.setAddress("456 Main Street");
        updateDto.setCity("Bellevue");
        updateDto.setState("WA");
        updateDto.setZip("98004");
    }

    // ============================
    // CREATE PROFILE TESTS
    // ============================

    // Test 1: Preserve profile creation during registration
    @Test
    void shouldCreateProfile()
    {
        Profile newProfile = new Profile();
        newProfile.setUserId(3);

        when(profileRepository.save(newProfile))
                .thenReturn(newProfile);

        Profile result = profileService.create(newProfile);

        assertNotNull(result);
        assertEquals(3, result.getUserId());
        assertEquals("", result.getFirstName());
        assertEquals("", result.getEmail());

        verify(profileRepository).save(newProfile);
    }

    // ============================
    // GET PROFILE TESTS
    // ============================

    // Test 2: Retrieve an existing profile
    @Test
    void shouldReturnExistingProfile()
    {
        when(profileRepository.findById(1))
                .thenReturn(Optional.of(existingProfile));

        Profile result = profileService.getByUserId(1);

        assertNotNull(result);
        assertEquals(1, result.getUserId());
        assertEquals("Alex", result.getFirstName());
        assertEquals("Morgan", result.getLastName());
        assertEquals("alex@example.com", result.getEmail());

        verify(profileRepository).findById(1);
    }

    // Test 3: Return 404 when profile does not exist
    @Test
    void shouldThrowNotFoundWhenProfileDoesNotExist()
    {
        when(profileRepository.findById(999))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> profileService.getByUserId(999)
        );

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatusCode()
        );

        assertEquals(
                "Profile not found",
                exception.getReason()
        );
    }

    // Test 4: Retrieve an empty profile
    @Test
    void shouldReturnEmptyProfile()
    {
        Profile emptyProfile = new Profile();
        emptyProfile.setUserId(2);

        when(profileRepository.findById(2))
                .thenReturn(Optional.of(emptyProfile));

        Profile result = profileService.getByUserId(2);

        assertEquals(2, result.getUserId());
        assertEquals("", result.getFirstName());
        assertEquals("", result.getLastName());
        assertEquals("", result.getEmail());
        assertEquals("", result.getPhone());
        assertEquals("", result.getAddress());
        assertEquals("", result.getCity());
        assertEquals("", result.getState());
        assertEquals("", result.getZip());
    }

    // ============================
    // UPDATE PROFILE TESTS
    // ============================

    // Test 5: Update all permitted profile fields
    @Test
    void shouldUpdateAllProfileFields()
    {
        when(profileRepository.findById(1))
                .thenReturn(Optional.of(existingProfile));

        Profile result =
                profileService.updateProfile(1, updateDto);

        assertEquals("Alexander", result.getFirstName());
        assertEquals("Johnson", result.getLastName());
        assertEquals("4251234567", result.getPhone());
        assertEquals("alexander@example.com", result.getEmail());
        assertEquals("456 Main Street", result.getAddress());
        assertEquals("Bellevue", result.getCity());
        assertEquals("WA", result.getState());
        assertEquals("98004", result.getZip());

        verify(profileRepository).findById(1);
    }

    // Test 6: Preserve the original user ID
    @Test
    void shouldPreserveOriginalUserId()
    {
        when(profileRepository.findById(1))
                .thenReturn(Optional.of(existingProfile));

        Profile result =
                profileService.updateProfile(1, updateDto);

        assertEquals(1, result.getUserId());

        verify(profileRepository).findById(1);
    }

    // Test 7: Reject updates to nonexistent profiles
    @Test
    void shouldThrowNotFoundWhenUpdatingMissingProfile()
    {
        when(profileRepository.findById(999))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> profileService.updateProfile(999, updateDto)
        );

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatusCode()
        );

        verify(profileRepository, never()).save(any(Profile.class));
    }

    // Test 8: Normalize leading and trailing whitespace
    @Test
    void shouldTrimProfileFields()
    {
        updateDto.setFirstName("  Alexander  ");
        updateDto.setLastName("  Johnson  ");
        updateDto.setPhone("  4251234567  ");
        updateDto.setEmail("  alexander@example.com  ");
        updateDto.setAddress("  456 Main Street  ");
        updateDto.setCity("  Bellevue  ");
        updateDto.setState("  WA  ");
        updateDto.setZip("  98004  ");

        when(profileRepository.findById(1))
                .thenReturn(Optional.of(existingProfile));

        Profile result =
                profileService.updateProfile(1, updateDto);

        assertEquals("Alexander", result.getFirstName());
        assertEquals("Johnson", result.getLastName());
        assertEquals("4251234567", result.getPhone());
        assertEquals("alexander@example.com", result.getEmail());
        assertEquals("456 Main Street", result.getAddress());
        assertEquals("Bellevue", result.getCity());
        assertEquals("WA", result.getState());
        assertEquals("98004", result.getZip());
    }

    // Test 9: Allow customers to clear profile information
    @Test
    void shouldAllowEmptyProfileFields()
    {
        updateDto.setFirstName("");
        updateDto.setLastName("");
        updateDto.setPhone("");
        updateDto.setEmail("");
        updateDto.setAddress("");
        updateDto.setCity("");
        updateDto.setState("");
        updateDto.setZip("");

        when(profileRepository.findById(1))
                .thenReturn(Optional.of(existingProfile));

        Profile result =
                profileService.updateProfile(1, updateDto);

        assertEquals(1, result.getUserId());
        assertEquals("", result.getFirstName());
        assertEquals("", result.getLastName());
        assertEquals("", result.getPhone());
        assertEquals("", result.getEmail());
        assertEquals("", result.getAddress());
        assertEquals("", result.getCity());
        assertEquals("", result.getState());
        assertEquals("", result.getZip());
    }

    // Test 10: Avoid unnecessary repository operations
    @Test
    void shouldUpdateWithoutExplicitSaveOrExtraLookup()
    {
        when(profileRepository.findById(1))
                .thenReturn(Optional.of(existingProfile));

        profileService.updateProfile(1, updateDto);

        // Only one repository lookup is needed
        verify(profileRepository, times(1)).findById(1);

        // Hibernate dirty checking handles persistence
        verify(profileRepository, never()).save(any(Profile.class));

        // Ensure no additional repository operations occur
        verifyNoMoreInteractions(profileRepository);
    }

    // Test 11: Update only the requested profile
    @Test
    void shouldUpdateOnlyRequestedProfile()
    {
        Profile secondProfile = new Profile(
                2,
                "Sarah",
                "Smith",
                "4259876543",
                "sarah@example.com",
                "789 Main Street",
                "Redmond",
                "WA",
                "98052"
        );

        when(profileRepository.findById(2))
                .thenReturn(Optional.of(secondProfile));

        Profile result =
                profileService.updateProfile(2, updateDto);

        assertEquals(2, result.getUserId());
        assertEquals("Alexander", result.getFirstName());

        // The first customer's profile remains unchanged
        assertEquals("Alex", existingProfile.getFirstName());
        assertEquals("alex@example.com", existingProfile.getEmail());

        verify(profileRepository).findById(2);
        verify(profileRepository, never()).findById(1);
    }
}