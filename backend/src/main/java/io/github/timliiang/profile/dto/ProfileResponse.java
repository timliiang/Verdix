package io.github.timliiang.profile.dto;

import io.github.timliiang.review.dto.MyReviewResponse;

import java.time.LocalDateTime;
import java.util.List;

// A member's profile as any signed-in member sees it. Only public details: no email, no user id.
// Mirrors Profile in frontend/src/api/profileApi.ts.
//
// A private profile (Settings > Privacy) seen by anyone but its owner carries only the name and
// photo: bio, stats and favourite are null and the lists empty, and privateProfile is true so the
// page can say why. The owner always sees everything, plus privateProfile to remind them.
//
// genres and decades are the filter options for this member's review list: only the ones that
// would match at least one review, so no filter chip ever leads to an empty list.
public record ProfileResponse(
        String username,
        // The friendly name ("Tim Liang"), or null to show the username.
        String displayName,
        boolean privateProfile,
        // Null when the member has no profile picture.
        String imageUrl,
        String bio,
        LocalDateTime memberSince,
        ProfileStats stats,
        // The pinned favourite with the member's review of it, or null when none is pinned.
        MyReviewResponse favourite,
        // A-Z, each with how many reviews it covers.
        List<GenreCount> genres,
        // Newest first, as first years (1990 = the 1990s).
        List<Integer> decades
) {}
