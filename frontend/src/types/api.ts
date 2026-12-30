// The backend's own shapes, field for field. Each type names the Java class it
// mirrors. If a DTO changes, change it here and the compiler finds every use.

/* org.yearup.models.Category */
export interface Category {
  categoryId: number;
  name: string;
  description: string | null;
}

/* org.yearup.models.Product */
export interface Product {
  productId: number;
  name: string;
  price: number;
  categoryId: number;
  description: string | null;
  subCategory: string | null;
  stock: number;
  featured: boolean;
  imageUrl: string | null;
}

export interface ProductFilter {
  cat?: number;
  minPrice?: number;
  maxPrice?: number;
  subCategory?: string;
}

/* org.yearup.models.ShoppingCart: items is an object keyed by product id */
export interface CartLine {
  product: Product;
  quantity: number;
  discountPercent: number;
  lineTotal: number;
}
export interface Cart {
  items: Record<string, CartLine>;
  total: number;
}

/* org.yearup.models.dto.OrderResponseDto */
export interface OrderItem {
  productId: number;
  productName: string;
  salesPrice: number;
  quantity: number;
  discount: number;
  lineTotal: number;
}
export interface Order {
  orderId: number;
  /** LocalDateTime in UTC, sent without a zone. */
  date: string;
  /** The name at checkout. Null for orders placed before names were saved. */
  customerName: string | null;
  address: string;
  city: string;
  state: string;
  zip: string;
  items: OrderItem[];
  /** False for such an old order: its items show the products' present names. */
  productNamesRecorded: boolean;
  subtotal: number;
  shippingAmount: number;
  discount: number;
  total: number;
}

export interface OrderPage {
  orders: Order[];
  /** On all pages together */
  total: number;
}

/* org.yearup.models.User */
export interface User {
  id: number;
  username: string;
  authorities: { name: string }[];
}
export interface LoginResponse {
  token: string;
  user: User;
}

/* org.yearup.models.Profile and UpdateProfileDto */
export interface ProfileFields {
  firstName: string;
  lastName: string;
  phone: string;
  email: string;
  address: string;
  city: string;
  state: string;
  zip: string;
}
export type Profile = { userId: number } & { [K in keyof ProfileFields]: string | null };

export interface MediaAsset {
  kind: string;
  role: string;
  url: string;
  posterUrl: string | null;
  altText: string | null;
  sourceUrl: string | null;
  author: string | null;
  license: string | null;
}

export interface CountrySummary {
  countryId: number;
  isoCode: string;
  name: string;
  cuisineName: string;
  latitude: number;
  longitude: number;
  headline: string | null;
}
export interface CountryDetail extends CountrySummary {
  description: string | null;
  media: MediaAsset[];
}

export type Difficulty = 'EASY' | 'MEDIUM' | 'HARD';

export type DietaryTag =
  | 'MEAT'
  | 'BEEF'
  | 'PORK'
  | 'POULTRY'
  | 'FISH'
  | 'SHELLFISH'
  | 'DAIRY'
  | 'EGG'
  | 'GLUTEN'
  | 'SOY'
  | 'PEANUT'
  | 'TREE_NUT'
  | 'SESAME'
  | 'ALCOHOL'
  | 'ANIMAL_RENNET';

export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface RecipeSummary {
  recipeId: number;
  slug: string;
  name: string;
  localName: string | null;
  description: string;
  countryId: number;
  countryName: string;
  cuisineName: string;
  servings: number;
  totalMinutes: number;
  difficulty: Difficulty;
  spiceLevel: number;
}
export interface RecipeDetail {
  recipeId: number;
  slug: string;
  name: string;
  localName: string | null;
  description: string;
  story: string | null;
  servings: number;
  prepMinutes: number;
  cookMinutes: number;
  restMinutes: number;
  totalMinutes: number;
  difficulty: Difficulty;
  spiceLevel: number;
  country: { countryId: number; isoCode: string; name: string; cuisineName: string };
  ingredientTags: DietaryTag[];
  media: MediaAsset[];
}
export interface RecipeFilter {
  search?: string;
  countryId?: number;
  difficulty?: Difficulty;
  maxSpiceLevel?: number;
  maxTotalMinutes?: number;
  excludeTags?: DietaryTag[];
  page?: number;
  size?: number;
  sort?: 'name' | 'totalMinutes' | 'spiceLevel';
  direction?: 'asc' | 'desc';
}

export interface IngredientProduct {
  productId: number;
  name: string;
  price: number;
  packageQuantity: number;
  packageUnit: string;
  inStock: boolean;
  imageUrl: string | null;
}
export interface RecipeIngredient {
  ingredientId: number;
  name: string;
  displayQuantity: number;
  displayUnit: string;
  requiredQuantity: number;
  baseUnit: string;
  preparation: string | null;
  optional: boolean;
  staple: boolean;
  products: IngredientProduct[];
}
export interface RecipeIngredients {
  recipeId: number;
  servings: number;
  ingredients: RecipeIngredient[];
}
export interface RecipeStep {
  stepNumber: number;
  instruction: string;
  timerSeconds: number | null;
}
export interface RecipeSteps {
  recipeId: number;
  steps: RecipeStep[];
}

export interface Visual {
  key: string;
  state: 'READY' | 'UNAVAILABLE';
  assets: MediaAsset[];
}

export type CoverageStatus =
  'IN_CART' | 'PARTIAL' | 'MISSING' | 'CONFIRMED_BY_CUSTOMER' | 'UNCONFIRMED_STAPLE';
export type PurchaseStatus = 'NOT_NEEDED' | 'AVAILABLE' | 'INSUFFICIENT_STOCK' | 'NOT_SOLD';

export interface PurchaseOption {
  productId: number;
  productName: string;
  packageQuantity: number;
  packages: number;
  unitPrice: number;
  lineTotal: number;
  visual: Visual;
}
export interface IngredientMatch {
  ingredientId: number;
  name: string;
  preparation: string | null;
  optional: boolean;
  staple: boolean;
  required: boolean;
  coverageStatus: CoverageStatus;
  unit: string;
  requiredQuantity: number;
  cartQuantity: number;
  missingQuantity: number;
  purchaseStatus: PurchaseStatus;
  purchase: PurchaseOption | null;
  cartExceedsStock: boolean;
  visual: Visual;
}
/* org.yearup.models.dto.RecipeRecommendationDto */
export interface Recommendation {
  rank: number | null;
  recipe: {
    recipeId: number;
    slug: string;
    name: string;
    localName: string | null;
    originalServings: number;
    totalMinutes: number;
    difficulty: Difficulty;
    spiceLevel: number;
    visual: Visual;
  };
  country: {
    countryId: number;
    isoCode: string;
    name: string;
    cuisineName: string;
    visual: Visual;
  };
  servings: number;
  match: {
    coveredIngredients: number;
    requiredIngredients: number;
    percent: number | null;
    quantityCoveragePercent: number | null;
  };
  readiness: { requiredInCart: boolean; missingPurchasable: boolean; confirmedAtHome: boolean };
  additionalCost: number;
  quoteFingerprint: string;
  ingredients: IngredientMatch[];
  summary: string | null;
}
export interface CookingStage {
  stepId: number;
  stepNumber: number;
  instruction: string;
  timerSeconds: number | null;
}
export interface RecommendationDetail {
  recommendation: Recommendation;
  stages: CookingStage[];
  notices: string[];
}
export interface Selection {
  servings?: number;
  confirmedIngredientIds?: number[];
  includedOptionalIngredientIds?: number[];
  includedStapleIngredientIds?: number[];
}
export interface AddMissingRequest extends Selection {
  quoteFingerprint: string;
}
export interface AddMissingResponse {
  recipeId: number;
  recipeName: string;
  servings: number;
  addedItems: {
    ingredientId: number;
    ingredientName: string;
    missingQuantity: number;
    unit: string;
    productId: number;
    productName: string;
    packageQuantity: number;
    packagesAdded: number;
    unitPrice: number;
    lineTotal: number;
  }[];
  addedSubtotal: number;
  unavailable: {
    ingredientId: number;
    name: string;
    missingQuantity: number;
    unit: string;
    reason: PurchaseStatus;
  }[];
  cart: Cart;
}

export type AiFallbackReason =
  'DISABLED' | 'BUSY' | 'UNAVAILABLE' | 'INVALID_RESPONSE' | 'INDEXING';
export interface Explanation {
  recipeId: number;
  text: string;
  source: 'AI_SELECTED' | 'TEMPLATE';
  fallbackReason: AiFallbackReason | null;
}

/* org.yearup.models.dto.ChefCriteriaDto: unknown fields are rejected with 400 */
export type Diet = 'VEGETARIAN' | 'VEGAN' | 'PESCATARIAN';
export interface ChefCriteria {
  countryIds?: number[] | null;
  excludedCountryIds?: number[] | null;
  maxBudget?: number | null;
  maxTotalMinutes?: number | null;
  servings?: number | null;
  includedIngredients?: { anyOf: number[] }[] | null;
  excludedIngredientIds?: number[] | null;
  excludedTags?: DietaryTag[] | null;
  diets?: Diet[] | null;
  minSpiceLevel?: number | null;
  maxSpiceLevel?: number | null;
  difficulties?: Difficulty[] | null;
  useCart?: boolean;
  confirmedIngredientIds?: number[] | null;
  searchText?: string | null;
}
export interface ChefRequest {
  message?: string;
  criteria?: ChefCriteria;
  limit?: number;
}
export interface Cost {
  amount: number;
  complete: boolean;
}
export type CostBasis = 'FULL_RECIPE' | 'WITH_CART' | 'WITH_CONFIRMED' | 'WITH_CART_AND_CONFIRMED';
export interface ChefResult {
  recommendation: Recommendation;
  costs: {
    fullRecipe: Cost;
    withCart: Cost;
    withConfirmed: Cost;
    withCartAndConfirmed: Cost;
    budgetBasis: CostBasis;
  };
  matchedIngredientIds: number[];
  matchesSearchWords: boolean | null;
  stages: CookingStage[];
}
export interface ChefResponse {
  outcome: 'FOUND' | 'NO_MATCHES' | 'CART_EMPTY' | 'CLARIFICATION_NEEDED';
  criteria: ChefCriteria;
  understood: { constraint: string; label: string }[];
  clarifications: {
    reason: string;
    term: string | null;
    message: string;
    options: { label: string; criteria: ChefCriteria }[];
  }[];
  totalMatches: number;
  results: ChefResult[];
  relaxations: { constraint: string; label: string; matches: number; criteria: ChefCriteria }[];
  suggestedConfirmations: { ingredientId: number; name: string }[];
  search: { mode: 'NOT_NEEDED' | 'HYBRID' | 'KEYWORDS'; fallbackReason: AiFallbackReason | null };
  notices: string[];
}
