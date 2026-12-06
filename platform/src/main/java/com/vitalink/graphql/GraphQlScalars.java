package com.vitalink.graphql;

import graphql.GraphQLContext;
import graphql.execution.CoercedVariables;
import graphql.language.StringValue;
import graphql.language.Value;
import graphql.schema.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.graphql.execution.RuntimeWiringConfigurer;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import java.util.function.Function;

/** ISO-8601 DateTime (Instant) and Date (LocalDate) scalars without an extra dependency. */
@Configuration
public class GraphQlScalars {

    @Bean
    RuntimeWiringConfigurer scalars() {
        return wiring -> wiring
                .scalar(isoScalar("DateTime", Instant.class, Instant::parse))
                .scalar(isoScalar("Date", LocalDate.class, LocalDate::parse));
    }

    private static <T> GraphQLScalarType isoScalar(String name, Class<T> type, Function<String, T> parser) {
        return GraphQLScalarType.newScalar().name(name).description("ISO-8601 " + name)
                .coercing(new Coercing<T, String>() {
                    @Override
                    public String serialize(Object value, GraphQLContext ctx, Locale locale) {
                        if (type.isInstance(value)) return value.toString();
                        throw new CoercingSerializeException("Expected " + type.getSimpleName());
                    }

                    @Override
                    public T parseValue(Object input, GraphQLContext ctx, Locale locale) {
                        try { return parser.apply(input.toString()); }
                        catch (RuntimeException e) { throw new CoercingParseValueException("Invalid " + name + ": " + input); }
                    }

                    @Override
                    public T parseLiteral(Value<?> input, CoercedVariables vars, GraphQLContext ctx, Locale locale) {
                        if (input instanceof StringValue s) return parseValue(s.getValue(), ctx, locale);
                        throw new CoercingParseLiteralException(name + " must be a string");
                    }
                }).build();
    }
}
