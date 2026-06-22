package com.flyfish.agent.agent.healthagent;

import com.flyfish.agent.infrastructure.util.JackSonUtils;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 健管智能体内部工具集。
 *
 * <p>当前为 Mock 数据实现，用于打通主-子智能体协作链路并支持前端演示。
 * 后续接入真实数据源（HIS / EMR / 健康档案系统 / 可穿戴设备）时，
 * 只需替换各方法内部的数据获取逻辑，工具签名与返回结构保持不变。
 *
 * <p>工具清单：
 * <ul>
 *   <li>{@link #queryDiseaseProfile} - 查询疾病档案</li>
 *   <li>{@link #queryHealthMetrics} - 查询健康指标</li>
 *   <li>{@link #queryExaminationReport} - 查询检查检验报告</li>
 *   <li>{@link #queryMedicationRecord} - 查询用药记录</li>
 * </ul>
 *
 * @since 2026-06-22
 */
@Slf4j
public class HealthAgentTools {

    /** 演示用户ID，工具未传入 userId 时使用 */
    private static final String DEFAULT_USER_ID = "U20260001";

    private static String resolveUserId(String userId) {
        return (userId == null || userId.isBlank()) ? DEFAULT_USER_ID : userId.trim();
    }

    private static String toJson(Object data) {
        return JackSonUtils.toJson(data);
    }

    // ============================ 疾病档案 ============================

    @Tool(
            name = "query_disease_profile",
            description = """
                    查询用户的疾病档案信息，包括既往病史、确诊疾病、严重程度、当前控制状态、主治医生等。
                    在制定健康管理方案前，必须先调用本工具了解用户的疾病背景。""")
    public String queryDiseaseProfile(
            @ToolParam(name = "userId", description = "用户ID，可选；未提供则查询默认演示用户", required = false)
            String userId) {
        String uid = resolveUserId(userId);
        log.info("查询疾病档案, userId={}", uid);

        List<Map<String, Object>> diseases = new ArrayList<>();

        Map<String, Object> d1 = new LinkedHashMap<>();
        d1.put("diseaseName", "2型糖尿病");
        d1.put("icdCode", "E11.9");
        d1.put("diagnoseDate", "2021-03-15");
        d1.put("severity", "中度");
        d1.put("controlStatus", "控制一般");
        d1.put("currentStage", "糖尿病肾病III期");
        d1.put("mainDoctor", "张主任（内分泌科）");
        d1.put("notes", "空腹血糖波动在 7-9 mmol/L，需加强饮食控制");
        diseases.add(d1);

        Map<String, Object> d2 = new LinkedHashMap<>();
        d2.put("diseaseName", "原发性高血压");
        d2.put("icdCode", "I10.x");
        d2.put("diagnoseDate", "2020-08-20");
        d2.put("severity", "2级");
        d2.put("controlStatus", "控制良好");
        d2.put("currentStage", "无靶器官损害");
        d2.put("mainDoctor", "李医生（心内科）");
        d2.put("notes", "规律服药，血压维持在 130/80 mmHg 左右");
        diseases.add(d2);

        Map<String, Object> d3 = new LinkedHashMap<>();
        d3.put("diseaseName", "高脂血症");
        d3.put("icdCode", "E78.5");
        d3.put("diagnoseDate", "2021-03-15");
        d3.put("severity", "轻度");
        d3.put("controlStatus", "控制不佳");
        d3.put("currentStage", "混合型高脂血症");
        d3.put("mainDoctor", "张主任（内分泌科）");
        d3.put("notes", "LDL-C 偏高，需调整饮食结构");
        diseases.add(d3);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("userId", uid);
        result.put("queryDate", LocalDate.now().toString());
        result.put("diseaseCount", diseases.size());
        result.put("diseases", diseases);
        result.put("allergyHistory", List.of("青霉素过敏"));
        result.put("familyHistory", List.of("父亲有糖尿病史", "母亲有高血压病史"));

        return toJson(result);
    }

    // ============================ 健康指标 ============================

    @Tool(
            name = "query_health_metrics",
            description = """
                    查询用户最近一次的健康指标数据，包括血压、血糖、血脂、BMI、心率、腰围等体检关键指标。
                    用于评估当前健康状况和方案执行效果。""")
    public String queryHealthMetrics(
            @ToolParam(name = "userId", description = "用户ID，可选；未提供则查询默认演示用户", required = false)
            String userId) {
        String uid = resolveUserId(userId);
        log.info("查询健康指标, userId={}", uid);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("userId", uid);
        result.put("measureDate", "2026-06-18");
        result.put("dataSource", "最近一次体检");

        Map<String, Object> bloodPressure = new LinkedHashMap<>();
        bloodPressure.put("systolic", 138);
        bloodPressure.put("diastolic", 86);
        bloodPressure.put("unit", "mmHg");
        bloodPressure.put("status", "偏高（正常值<130/80）");
        result.put("bloodPressure", bloodPressure);

        Map<String, Object> bloodGlucose = new LinkedHashMap<>();
        bloodGlucose.put("fastingGlucose", 8.2);
        bloodGlucose.put("postprandialGlucose", 11.5);
        bloodGlucose.put("hba1c", 7.8);
        bloodGlucose.put("unit", "mmol/L（HbA1c为百分比）");
        bloodGlucose.put("status", "控制不佳（HbA1c目标<7%）");
        result.put("bloodGlucose", bloodGlucose);

        Map<String, Object> bloodLipid = new LinkedHashMap<>();
        bloodLipid.put("totalCholesterol", 5.8);
        bloodLipid.put("ldlC", 3.9);
        bloodLipid.put("hdlC", 1.1);
        bloodLipid.put("triglyceride", 2.3);
        bloodLipid.put("unit", "mmol/L");
        bloodLipid.put("status", "LDL-C偏高（糖尿病目标<2.6）");
        result.put("bloodLipid", bloodLipid);

        Map<String, Object> bodyComposition = new LinkedHashMap<>();
        bodyComposition.put("height", 172);
        bodyComposition.put("weight", 78.5);
        bodyComposition.put("bmi", 26.5);
        bodyComposition.put("waistline", 92);
        bodyComposition.put("status", "超重（BMI 24-27.9），腹型肥胖（腰围男>90）");
        result.put("bodyComposition", bodyComposition);

        Map<String, Object> vitalSigns = new LinkedHashMap<>();
        vitalSigns.put("heartRate", 78);
        vitalSigns.put("unit", "次/分");
        vitalSigns.put("status", "正常");
        result.put("vitalSigns", vitalSigns);

        return toJson(result);
    }

    // ============================ 检查检验报告 ============================

    @Tool(
            name = "query_examination_report",
            description = """
                    查询用户最近的检查检验报告，包括血常规、尿常规、肝肾功能、影像检查等。
                    可按类型筛选。用于了解病情进展和并发症筛查。""")
    public String queryExaminationReport(
            @ToolParam(name = "userId", description = "用户ID，可选；未提供则查询默认演示用户", required = false)
            String userId,
            @ToolParam(name = "reportType", description = "报告类型筛选，可选。可选值：blood_routine(血常规)、urine_routine(尿常规)、liver_kidney(肝肾功能)、imaging(影像)、all(全部)", required = false)
            String reportType) {
        String uid = resolveUserId(userId);
        String type = (reportType == null || reportType.isBlank()) ? "all" : reportType.trim().toLowerCase();
        log.info("查询检查检验报告, userId={}, reportType={}", uid, type);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("userId", uid);
        result.put("reportDate", "2026-06-18");

        if (type.equals("all") || type.equals("blood_routine")) {
            Map<String, Object> bloodRoutine = new LinkedHashMap<>();
            bloodRoutine.put("type", "血常规");
            bloodRoutine.put("items", List.of(
                    metric("白细胞", "6.8", "10^9/L", "4-10", "正常"),
                    metric("红细胞", "4.5", "10^12/L", "4-5.5", "正常"),
                    metric("血红蛋白", "142", "g/L", "120-160", "正常"),
                    metric("血小板", "210", "10^9/L", "100-300", "正常")
            ));
            result.put("bloodRoutine", bloodRoutine);
        }

        if (type.equals("all") || type.equals("urine_routine")) {
            Map<String, Object> urineRoutine = new LinkedHashMap<>();
            urineRoutine.put("type", "尿常规");
            urineRoutine.put("items", List.of(
                    metric("尿糖", "++", "—", "阴性", "异常"),
                    metric("尿蛋白", "+", "—", "阴性", "异常"),
                    metric("尿酮体", "阴性", "—", "阴性", "正常"),
                    metric("尿隐血", "阴性", "—", "阴性", "正常")
            ));
            urineRoutine.put("notes", "尿糖、尿蛋白阳性，提示血糖控制不佳，需警惕糖尿病肾病进展");
            result.put("urineRoutine", urineRoutine);
        }

        if (type.equals("all") || type.equals("liver_kidney")) {
            Map<String, Object> liverKidney = new LinkedHashMap<>();
            liverKidney.put("type", "肝肾功能");
            liverKidney.put("items", List.of(
                    metric("谷丙转氨酶(ALT)", "35", "U/L", "0-40", "正常"),
                    metric("谷草转氨酶(AST)", "28", "U/L", "0-40", "正常"),
                    metric("肌酐", "96", "μmol/L", "44-133", "正常"),
                    metric("尿素氮", "6.2", "mmol/L", "2.9-7.1", "正常"),
                    metric("尿酸", "420", "μmol/L", "149-416", "偏高"),
                    metric("eGFR", "82", "mL/min/1.73m²", ">90", "轻度下降")
            ));
            liverKidney.put("notes", "eGFR轻度下降，尿酸偏高，提示早期肾功能受损，需定期复查");
            result.put("liverKidney", liverKidney);
        }

        if (type.equals("all") || type.equals("imaging")) {
            Map<String, Object> imaging = new LinkedHashMap<>();
            imaging.put("type", "影像检查");
            imaging.put("items", List.of(
                    Map.of("examName", "胸部X光", "date", "2026-06-18", "finding", "心肺膈未见明显异常"),
                    Map.of("examName", "颈动脉超声", "date", "2026-06-18", "finding", "双侧颈动脉内膜增厚（1.2mm），未见明显斑块"),
                    Map.of("examName", "眼底检查", "date", "2026-06-18", "finding", "可见微血管瘤，提示糖尿病视网膜病变I期")
            ));
            imaging.put("notes", "眼底出现微血管瘤，需每年复查眼底，警惕糖尿病视网膜病变进展");
            result.put("imaging", imaging);
        }

        return toJson(result);
    }

    // ============================ 用药记录 ============================

    @Tool(
            name = "query_medication_record",
            description = """
                    查询用户当前用药和历史用药记录，包括药品名称、剂量、频次、开药医生、用药状态等。
                    用于评估用药依从性和方案调整。""")
    public String queryMedicationRecord(
            @ToolParam(name = "userId", description = "用户ID，可选；未提供则查询默认演示用户", required = false)
            String userId) {
        String uid = resolveUserId(userId);
        log.info("查询用药记录, userId={}", uid);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("userId", uid);
        result.put("queryDate", LocalDate.now().toString());

        List<Map<String, Object>> currentMedications = new ArrayList<>();
        currentMedications.add(medication("二甲双胍缓释片", "0.5g", "每日两次，早晚餐后", "降糖药", "内分泌科", "张主任", "2026-05-20", "正在服用"));
        currentMedications.add(medication("格列美脲片", "2mg", "每日一次，早餐前", "降糖药", "内分泌科", "张主任", "2026-05-20", "正在服用"));
        currentMedications.add(medication("氨氯地平片", "5mg", "每日一次，晨起", "降压药", "心内科", "李医生", "2026-05-20", "正在服用"));
        currentMedications.add(medication("阿托伐他汀钙片", "20mg", "每晚一次", "降脂药", "内分泌科", "张主任", "2026-05-20", "正在服用"));
        result.put("currentMedications", currentMedications);

        List<Map<String, Object>> historyMedications = new ArrayList<>();
        historyMedications.add(medication("瑞格列奈片", "1mg", "每日三次，餐前", "降糖药", "内分泌科", "张主任", "2026-02-10", "已停药（效果不佳）"));
        result.put("historyMedications", historyMedications);

        Map<String, Object> adherence = new LinkedHashMap<>();
        adherence.put("overallScore", "75%");
        adherence.put("assessment", "用药依从性一般");
        adherence.put("issues", List.of("偶尔漏服二甲双胍晨起剂量", "格列美脲时有自行减量"));
        result.put("medicationAdherence", adherence);

        return toJson(result);
    }

    // ============================ 辅助方法 ============================

    private static Map<String, Object> metric(String name, String value, String unit, String referenceRange, String status) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", name);
        m.put("value", value);
        m.put("unit", unit);
        m.put("referenceRange", referenceRange);
        m.put("status", status);
        return m;
    }

    private static Map<String, Object> medication(String name, String dosage, String frequency, String category,
                                                    String department, String doctor, String prescribeDate, String status) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("drugName", name);
        m.put("dosage", dosage);
        m.put("frequency", frequency);
        m.put("category", category);
        m.put("department", department);
        m.put("doctor", doctor);
        m.put("prescribeDate", prescribeDate);
        m.put("status", status);
        return m;
    }
}
