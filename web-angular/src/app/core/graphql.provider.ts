import { inject } from '@angular/core';
import { provideApollo } from 'apollo-angular';
import { HttpLink } from 'apollo-angular/http';
import { ApolloLink, InMemoryCache, split } from '@apollo/client/core';
import { setContext } from '@apollo/client/link/context';
import { GraphQLWsLink } from '@apollo/client/link/subscriptions';
import { getMainDefinition } from '@apollo/client/utilities';
import { createClient } from 'graphql-ws';
import { AuthService } from './auth.service';

/** Queries/mutations over HTTP, subscriptions over graphql-ws; both carry the bearer token. */
export const provideGraphQL = () => provideApollo(() => {
  const auth = inject(AuthService);
  const http = inject(HttpLink).create({ uri: '/graphql' });

  const withAuth = setContext(() => ({ headers: { Authorization: `Bearer ${auth.token()}` } }));

  const wsUrl = `${location.protocol === 'https:' ? 'wss' : 'ws'}://${location.host}/graphql-ws`;
  const ws = new GraphQLWsLink(createClient({
    url: wsUrl,
    connectionParams: () => ({ Authorization: `Bearer ${auth.token()}` }),
    retryAttempts: Infinity,
  }));

  const link = split(
    ({ query }) => {
      const def = getMainDefinition(query);
      return def.kind === 'OperationDefinition' && def.operation === 'subscription';
    },
    ws,
    ApolloLink.from([withAuth, http]),
  );

  return {
    link,
    cache: new InMemoryCache({ typePolicies: { Patient: { keyFields: ['id'] }, Alert: { keyFields: ['id'] } } }),
    defaultOptions: { watchQuery: { fetchPolicy: 'cache-and-network' } },
  };
});
