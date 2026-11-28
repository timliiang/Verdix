package io.github.timliiang.ai;

import io.github.timliiang.ai.cache.AiResultCache;
import io.github.timliiang.ai.config.ClaudeProvider;
import io.github.timliiang.ai.context.RankedEntry;
import io.github.timliiang.ai.context.UserTaste;
import io.github.timliiang.ai.context.WatchRow;
import io.github.timliiang.ai.prompt.PromptLoader;
import io.github.timliiang.ai.ratelimit.AiRateLimiter;
import io.github.timliiang.ai.service.AiGateway;
import io.github.timliiang.review.ReviewTier;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.core.io.DefaultResourceLoader;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

// Shared setup for the AI service tests. No test here, or anywhere, reaches a real model.
public final class AiTestSupport {

    private AiTestSupport() {}

    // A ChatClient whose fluent chain is mocked end to end:
    //   client.prompt() -> spec; spec.system()/user()/options() -> spec (RETURNS_SELF);
    //   spec.call() -> call; call.entity(type, ...) -> whatever the test queues up.
    // The real AiGateway, PromptLoader and provider sit on top, so a service test exercises the
    // real retry, validation and caching logic with only the network replaced.
    public static final class FakeChat {
        public final ChatClient client = mock(ChatClient.class);
        public final ChatClient.ChatClientRequestSpec spec = mock(ChatClient.ChatClientRequestSpec.class, RETURNS_SELF);
        public final ChatClient.CallResponseSpec call = mock(ChatClient.CallResponseSpec.class);

        public FakeChat() {
            when(client.prompt()).thenReturn(spec);
            when(spec.call()).thenReturn(call);
        }

        // Each model call returns the next answer in turn.
        @SafeVarargs
        public final <T> void answers(Class<T> type, T first, T... more) {
            when(call.entity(eq(type), anyEntitySpec())).thenReturn(first, more);
        }

        public <T> void fails(Class<T> type, RuntimeException error) {
            when(call.entity(eq(type), anyEntitySpec())).thenThrow(error);
        }

        // How many times the model was actually called.
        public int calls() {
            return mockingDetails(call).getInvocations().size();
        }

        // The user messages sent, in order (the second one carries the retry's correction).
        public List<String> userMessages() {
            ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
            verify(spec, atLeast(0)).user(captor.capture());
            return captor.getAllValues();
        }

        public AiGateway gateway(AiResultCache cache, AiRateLimiter limiter) {
            return new AiGateway(new ClaudeProvider(client, "test-model"),
                    new PromptLoader(new DefaultResourceLoader()), cache, limiter);
        }

        @SuppressWarnings("unchecked")
        private static Consumer<ChatClient.EntityParamSpec> anyEntitySpec() {
            return any(Consumer.class);
        }
    }

    // A ranked list of n films for userId: tmdb ids 1001..100n, "Film 1".."Film n", the first
    // half LIKED and the rest FINE, scores falling from 9.9, one watch each logged on
    // `watched` (some in a theater, some with Sam, every third tagged "slow-burn").
    public static UserTaste taste(Long userId, int n, LocalDate watched) {
        List<RankedEntry> entries = new ArrayList<>();
        List<WatchRow> watches = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            long tmdbId = 1000L + i;
            List<String> tags = i % 3 == 0 ? List.of("slow-burn") : List.of();
            String platform = i % 2 == 0 ? "theater" : "netflix";
            String with = i % 4 == 0 ? "Sam" : null;
            entries.add(new RankedEntry(i, 100L + i, 500L + i, tmdbId, "Film " + i, 2000 + i,
                    "/p" + i + ".jpg", i % 2 == 0 ? List.of("Drama") : List.of("Drama", "Comedy"),
                    i <= (n + 1) / 2 ? ReviewTier.LIKED : ReviewTier.FINE, 9.9 - i * 0.1,
                    "Review of film " + i, watched, platform, with, tags, 1));
            watches.add(new WatchRow(100L + i, 500L + i, 1, watched, LocalDateTime.of(watched, java.time.LocalTime.NOON),
                    platform, with, tags));
        }
        return new UserTaste(userId, entries, watches);
    }
}
