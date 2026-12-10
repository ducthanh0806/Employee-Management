export interface DepartmentHeadcount {
  departmentId: number;
  departmentName: string;
  activeCount: number;
  percent: number;
}

export interface DashboardData {
  year: number;
  month: number | null;
  totalActive: number;
  totalResigned: number;
  newHires: number;
  resignedInPeriod: number;
  resignedWithoutDateCount: number;
  byDepartment: DepartmentHeadcount[];
}
