package org.yearup.service;

import org.springframework.stereotype.Service;
import org.yearup.models.Profile;
import org.yearup.repository.ProfileRepository;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.models.dto.UpdateProfileDto;
@Service
public class ProfileService
{
    private final ProfileRepository profileRepository;

    public ProfileService(ProfileRepository profileRepository)
    {
        this.profileRepository = profileRepository;
    }

    public Profile create(Profile profile)
    {
        return profileRepository.save(profile);
    }
    @Transactional(readOnly = true)
    public Profile getByUserId(int userId)
    {
        return profileRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Profile not found"
                ));
    }
    @Transactional
    public Profile updateProfile(int userId, UpdateProfileDto dto)
    {
        // Retrieve the existing customer's profile
        Profile profile = getByUserId(userId);

        // Update only the permitted fields
        profile.setFirstName(dto.getFirstName().trim());
        profile.setLastName(dto.getLastName().trim());
        profile.setPhone(dto.getPhone().trim());
        profile.setEmail(dto.getEmail().trim());
        profile.setAddress(dto.getAddress().trim());
        profile.setCity(dto.getCity().trim());
        profile.setState(dto.getState().trim());
        profile.setZip(dto.getZip().trim());

        // Hibernate automatically persists the changes
        return profile;
    }
}
