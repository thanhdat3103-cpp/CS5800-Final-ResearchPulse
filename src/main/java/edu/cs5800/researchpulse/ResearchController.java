package edu.cs5800.researchpulse;

import java.net.URI;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("api")
@RequestMapping("/api/searches")
public class ResearchController {
    public record Input(String topic, Integer fromYear, Integer toYear, Integer limit, WorkSearch.Rank rank, WorkSearch.Report report) {}
    private final ResearchFacade research;
    ResearchController(ResearchFacade research) { this.research = research; }

    @PostMapping
    ResponseEntity<?> submit(@RequestBody Input input) {
        var search = new WorkSearch.Builder(input.topic()).years(input.fromYear(), input.toYear())
            .limit(input.limit()).rank(input.rank()).report(input.report()).build();
        var id = research.submit(search);
        return ResponseEntity.accepted().location(URI.create("/api/searches/" + id)).body(Map.of("id",id));
    }
    @GetMapping("/{id}")
    Messaging.Result result(@PathVariable UUID id) { return research.get(id); }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Map<String,String> invalid(IllegalArgumentException e) { return Map.of("error", e.getMessage()); }
}
