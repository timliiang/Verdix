package io.github.timliiang.user;

import java.util.Collection;

// Whether one member may see (and so have features use) other members' taste data.
//
// An interface because the rule will change: today Verdix has no friends or following, so nobody
// may use anyone else's list. When following ships, a new implementation (say, "mutual follows")
// replaces SelfOnlyUserVisibilityService and every feature that asks gets the new rule at once.
public interface UserVisibilityService {

    // Throws AccessDeniedException (403) if the viewer may not see any one of the users.
    void requireVisible(Long viewerId, Collection<Long> userIds);
}
