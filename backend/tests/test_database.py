"""Database initialization tests."""

from pathlib import Path

from sqlalchemy import create_engine, inspect
from sqlalchemy.orm import sessionmaker

from app.database.entities import Base, Food, FoodSource, Nutrient


def test_create_tables(tmp_path: Path):
    db_file = tmp_path / "test.db"
    engine = create_engine(f"sqlite:///{db_file}")
    Base.metadata.create_all(bind=engine)
    tables = set(inspect(engine).get_table_names())
    assert "foods" in tables
    assert "nutrients" in tables
    assert "food_sources" in tables
    assert "prediction_history" in tables

    Session = sessionmaker(bind=engine)
    session = Session()
    source = FoodSource(name="Unit Test Source")
    session.add(source)
    session.flush()
    food = Food(
        name="Test Food",
        search_name="test food",
        source_id=source.id,
        external_id="1",
    )
    food.nutrients.append(
        Nutrient(nutrient_name="calories", amount_per_100g=100.0, unit="kcal")
    )
    session.add(food)
    session.commit()
    assert session.query(Food).count() == 1
    session.close()
