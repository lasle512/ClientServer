package ru.university.clothes.controller;

import java.util.List;

import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ru.university.clothes.api.ProductApi.AbcAnalysisDTOApi;
import ru.university.clothes.dto.AbcAnalysisDTOResponse;
import ru.university.clothes.service.AbcAnalysisDTOService;

@RequiredArgsConstructor
@RestController
@Slf4j
public class AbcAnalysisDTOController implements AbcAnalysisDTOApi {
    private final AbcAnalysisDTOService service;

    @Override
    public List<AbcAnalysisDTOResponse> abc() {
        log.debug("GET /api/analytics/abc");
        List<AbcAnalysisDTOResponse> result = service.analyze();
        log.debug("ABC analysis returned {} rows", result.size());
        return result;
    }

}
