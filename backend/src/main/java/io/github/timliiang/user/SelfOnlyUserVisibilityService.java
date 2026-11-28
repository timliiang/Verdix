package io.github.timliiang.user;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.Collection;

// Until friendships exist, a member can see only their own data. Deny by default: an id the rule
// doesn't know about is refused, never let through.
//
// TODO: replace with a follow-based implementation (e.g. mutual follows) once following exists.
@Service
public class SelfOnlyUserVisibilityService implements UserVisibilityService {

    @Override
    public void requireVisible(Long viewerId, Collection<Long> userIds) {
        for (Long id : userIds) {
            if (!viewerId.equals(id)) {
                throw new AccessDeniedException("You can only include people you follow. Following is coming soon.");
            }
        }
    }
}
