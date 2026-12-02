package com.example.backend.branch.controller;

import com.example.backend.branch.dto.BranchResponse;
import com.example.backend.branch.service.BranchService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(BranchController.class)
@AutoConfigureMockMvc(addFilters = false)
class BranchControllerWebMvcTests {
    @Autowired private MockMvc mvc;
    @MockitoBean private BranchService branches;

    @Test
    void returnsPublicBranchContractFromService() throws Exception {
        when(branches.findAllActive()).thenReturn(List.of(new BranchResponse(
                "branch-1", "co-so-a", "Cơ sở A", "Địa chỉ A", "0123456789", "",
                "08:00-17:00", "Mô tả")));

        mvc.perform(get("/api/public/branches"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("branch-1"))
                .andExpect(jsonPath("$[0].name").value("Cơ sở A"))
                .andExpect(jsonPath("$[0].hours").value("08:00-17:00"));
        verify(branches).findAllActive();
    }
}
