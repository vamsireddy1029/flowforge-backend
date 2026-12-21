package com.flowforge.engine.executors;

import com.flowforge.engine.StepContext;
import com.flowforge.engine.StepExecutionException;
import com.flowforge.engine.StepExecutor;
import com.flowforge.engine.StepResult;
import com.flowforge.enums.StepType;
import com.flowforge.exception.BadRequestException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * CONDITION - compares two values.
 * Config:
 *   {"left": "{{steps.Fetch user.statusCode}}", "operator": "EQUALS", "right": "200", "onFalse": "STOP"}
 *   operator: EQUALS, NOT_EQUALS, GREATER_THAN, GREATER_THAN_OR_EQUAL, LESS_THAN, LESS_THAN_OR_EQUAL,
 *             CONTAINS, STARTS_WITH, ENDS_WITH, MATCHES (regex), IS_EMPTY, IS_NOT_EMPTY  (right is not used by IS_*)
 *   onFalse:  STOP (default) = end the workflow successfully, remaining steps are SKIPPED
 *             FAIL           = fail the execution
 * Numbers are compared numerically when both sides are numeric, otherwise as text.
 */
@Component
public class ConditionStepExecutor implements StepExecutor {

    enum Operator { EQUALS, NOT_EQUALS, GREATER_THAN, GREATER_THAN_OR_EQUAL, LESS_THAN, LESS_THAN_OR_EQUAL,
        CONTAINS, STARTS_WITH, ENDS_WITH, MATCHES, IS_EMPTY, IS_NOT_EMPTY }

    @Override
    public StepType type() {
        return StepType.CONDITION;
    }

    @Override
    public void validate(Map<String, Object> config) {
        Operator op = operator(config);
        if (!config.containsKey("left")) {
            throw new BadRequestException("CONDITION: 'left' is required");
        }
        if (op != Operator.IS_EMPTY && op != Operator.IS_NOT_EMPTY && !config.containsKey("right")) {
            throw new BadRequestException("CONDITION: 'right' is required for operator " + op);
        }
        String onFalse = String.valueOf(config.getOrDefault("onFalse", "STOP")).toUpperCase();
        if (!onFalse.equals("STOP") && !onFalse.equals("FAIL")) {
            throw new BadRequestException("CONDITION: onFalse must be STOP or FAIL");
        }
    }

    @Override
    public StepResult execute(StepContext ctx) throws StepExecutionException {
        Map<String, Object> c = ctx.config();
        Operator op;
        boolean result;
        try {
            op = operator(c);
            result = evaluate(op, c.get("left"), c.get("right"));
        } catch (PatternSyntaxException e) {
            throw new StepExecutionException("Invalid regular expression in condition");
        } catch (BadRequestException e) {
            throw new StepExecutionException(e.getMessage());
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("result", result);
        out.put("left", c.get("left"));
        out.put("operator", op.name());
        out.put("right", c.get("right"));
        if (result) {
            return StepResult.of(out);
        }
        if ("FAIL".equalsIgnoreCase(String.valueOf(c.getOrDefault("onFalse", "STOP")))) {
            throw new StepExecutionException("Condition not met: " + c.get("left") + " " + op + " " + c.get("right"));
        }
        return StepResult.stop(out, "Condition evaluated to false, workflow stopped");
    }

    static boolean evaluate(Operator op, Object left, Object right) {
        String l = left == null ? "" : String.valueOf(left);
        String r = right == null ? "" : String.valueOf(right);
        return switch (op) {
            case IS_EMPTY -> l.isBlank();
            case IS_NOT_EMPTY -> !l.isBlank();
            case CONTAINS -> l.contains(r);
            case STARTS_WITH -> l.startsWith(r);
            case ENDS_WITH -> l.endsWith(r);
            case MATCHES -> Pattern.compile(r).matcher(l).matches();
            case EQUALS -> compare(l, r) == 0;
            case NOT_EQUALS -> compare(l, r) != 0;
            case GREATER_THAN -> compare(l, r) > 0;
            case GREATER_THAN_OR_EQUAL -> compare(l, r) >= 0;
            case LESS_THAN -> compare(l, r) < 0;
            case LESS_THAN_OR_EQUAL -> compare(l, r) <= 0;
        };
    }

    private static int compare(String l, String r) {
        try {
            return new BigDecimal(l.trim()).compareTo(new BigDecimal(r.trim()));
        } catch (NumberFormatException e) {
            return l.compareTo(r);
        }
    }

    private Operator operator(Map<String, Object> config) {
        Object op = config.get("operator");
        if (op == null) {
            throw new BadRequestException("CONDITION: 'operator' is required. One of " + Arrays.toString(Operator.values()));
        }
        try {
            return Operator.valueOf(String.valueOf(op).toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("CONDITION: unknown operator '" + op + "'. One of " + Arrays.toString(Operator.values()));
        }
    }
}
