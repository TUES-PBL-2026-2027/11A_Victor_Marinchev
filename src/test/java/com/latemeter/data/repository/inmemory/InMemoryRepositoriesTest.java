package com.latemeter.data.repository.inmemory;

import com.latemeter.data.repository.RepositoryContract;

/** Общите тестове на хранилищата срещу версиите в паметта; без база. */
class InMemoryRepositoriesTest extends RepositoryContract {

	@Override
	protected Repositories createRepositories() {
		InMemoryDatabase db = new InMemoryDatabase();
		return new Repositories(new InMemoryRouteRepository(db), new InMemoryStopRepository(db),
				new InMemoryTripRepository(db), new InMemoryStopTimeRepository(db),
				new InMemoryArrivalObservationRepository(db));
	}
}
