package com.vitalink.graphql;

import com.vitalink.shared.DomainException;
import com.vitalink.shared.NotFoundException;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.stereotype.Component;

/** Maps domain exceptions to typed GraphQL errors; unexpected errors never leak stack traces or PHI. */
@Component
public class GraphQlErrorResolver extends DataFetcherExceptionResolverAdapter {
    @Override
    protected GraphQLError resolveToSingleError(Throwable ex, DataFetchingEnvironment env) {
        ErrorType type = switch (ex) {
            case NotFoundException e -> ErrorType.NOT_FOUND;
            case DomainException e -> ErrorType.BAD_REQUEST;
            case IllegalArgumentException e -> ErrorType.BAD_REQUEST;
            default -> null;
        };
        if (type == null) return null; // fall through to Spring's default INTERNAL_ERROR handling
        return GraphqlErrorBuilder.newError(env).errorType(type).message(ex.getMessage()).build();
    }
}
