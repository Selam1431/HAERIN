"""The contract with Spring Boot. Unknown fields are rejected."""
from typing import Annotated

from pydantic import BaseModel, ConfigDict, Field, model_validator

OptionId = Annotated[str, Field(pattern=r"^[A-Z0-9_]{1,30}$")]


class Strict(BaseModel):
    model_config = ConfigDict(extra="forbid")


class Option(Strict):
    id: OptionId
    text: Annotated[str, Field(min_length=1, max_length=300)]


class ChoiceRequest(Strict):
    openings: Annotated[list[Option], Field(min_length=1, max_length=10)]
    highlights: Annotated[list[Option], Field(max_length=30)]
    closings: Annotated[list[Option], Field(min_length=1, max_length=10)]

    @model_validator(mode="after")
    def ids_are_unique(self):
        for options in (self.openings, self.highlights, self.closings):
            if len({option.id for option in options}) != len(options):
                raise ValueError("Option IDs must be unique")
        return self


class ChoiceResponse(Strict):
    openingId: str
    highlightId: str | None
    closingId: str


IndexVersion = Annotated[str, Field(pattern=r"^[0-9a-f]{64}$")]


class RecipeDocument(Strict):
    recipeId: Annotated[int, Field(gt=0, strict=True)]
    text: Annotated[str, Field(min_length=1, max_length=3000)]


class IndexRequest(Strict):
    version: IndexVersion
    documents: Annotated[list[RecipeDocument], Field(max_length=1000)]

    @model_validator(mode="after")
    def recipes_are_unique(self):
        ids = {document.recipeId for document in self.documents}
        if len(ids) != len(self.documents):
            raise ValueError("Recipe IDs must be unique")
        return self


class IndexResponse(Strict):
    recipes: int
    embedded: int


class SearchRequest(Strict):
    version: IndexVersion
    query: Annotated[str, Field(min_length=1, max_length=300)]


class RecipeScore(Strict):
    recipeId: int
    score: float


class SearchResponse(Strict):
    matches: list[RecipeScore]
