package com.connectflow.backend.service;

import com.connectflow.backend.dto.DashboardResponse;
import com.connectflow.backend.security.EmployeePrincipal;

public interface DashboardService {
    DashboardResponse getDashboard();

    DashboardResponse getDashboard(EmployeePrincipal actor);
}
