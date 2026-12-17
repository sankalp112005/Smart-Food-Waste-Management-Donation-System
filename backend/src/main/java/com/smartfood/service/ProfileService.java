package com.smartfood.service;

import com.smartfood.dto.DonorProfileRequest;
import com.smartfood.dto.DonorProfileResponse;
import com.smartfood.dto.NgoProfileRequest;
import com.smartfood.dto.NgoProfileResponse;
import com.smartfood.exception.BadRequestException;
import com.smartfood.exception.ResourceNotFoundException;
import com.smartfood.model.DonorProfile;
import com.smartfood.model.NgoProfile;
import com.smartfood.model.Role;
import com.smartfood.model.User;
import com.smartfood.repository.DonorProfileRepository;
import com.smartfood.repository.NgoProfileRepository;
import com.smartfood.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProfileService {

    private final UserRepository userRepository;
    private final DonorProfileRepository donorProfileRepository;
    private final NgoProfileRepository ngoProfileRepository;

    public ProfileService(
            UserRepository userRepository,
            DonorProfileRepository donorProfileRepository,
            NgoProfileRepository ngoProfileRepository) {
        this.userRepository = userRepository;
        this.donorProfileRepository = donorProfileRepository;
        this.ngoProfileRepository = ngoProfileRepository;
    }

    @Transactional
    public DonorProfileResponse upsertDonorProfile(String actorEmail, DonorProfileRequest request) {
        User targetUser = resolveTargetUser(actorEmail, request.userId(), Role.DONOR);
        DonorProfile profile = donorProfileRepository.findByUserId(targetUser.getId())
                .orElseGet(() -> new DonorProfile(
                        targetUser,
                        request.organizationName().trim(),
                        request.pickupAddress().trim()
                ));

        profile.setOrganizationName(request.organizationName().trim());
        profile.setPickupAddress(request.pickupAddress().trim());
        return DonorProfileResponse.from(donorProfileRepository.save(profile));
    }

    @Transactional
    public NgoProfileResponse upsertNgoProfile(String actorEmail, NgoProfileRequest request) {
        User targetUser = resolveTargetUser(actorEmail, request.userId(), Role.NGO);
        String regNo = request.registrationNo().trim();

        NgoProfile profile = ngoProfileRepository.findByUserId(targetUser.getId()).orElse(null);
        if (profile == null) {
            if (ngoProfileRepository.existsByRegistrationNo(regNo)) {
                throw new BadRequestException("NGO registration number already exists");
            }
            profile = new NgoProfile(
                    targetUser,
                    request.organizationName().trim(),
                    regNo,
                    request.pickupAddress().trim(),
                    request.serviceArea().trim()
            );
        } else {
            if (!profile.getRegistrationNo().equals(regNo) && ngoProfileRepository.existsByRegistrationNo(regNo)) {
                throw new BadRequestException("NGO registration number already exists");
            }
            profile.setOrganizationName(request.organizationName().trim());
            profile.setRegistrationNo(regNo);
            profile.setPickupAddress(request.pickupAddress().trim());
            profile.setServiceArea(request.serviceArea().trim());
        }

        return NgoProfileResponse.from(ngoProfileRepository.save(profile));
    }

    private User resolveTargetUser(String actorEmail, Long requestedUserId, Role requiredRole) {
        User actor = userRepository.findByEmail(actorEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated user not found"));

        User target = actor;
        if (requestedUserId != null && !requestedUserId.equals(actor.getId())) {
            if (actor.getRole() != Role.ADMIN) {
                throw new AccessDeniedException("Only ADMIN can update another user's profile");
            }
            target = userRepository.findById(requestedUserId)
                    .orElseThrow(() -> new ResourceNotFoundException("Target user not found: " + requestedUserId));
        }

        if (target.getRole() != requiredRole) {
            throw new BadRequestException("Target user must have role " + requiredRole);
        }
        return target;
    }
}
