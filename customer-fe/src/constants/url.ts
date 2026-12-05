const URL = {
  Home: "/",
  Login: "/login",
  Orders: "/orders",
  Cart: "/cart",
  AiSuggestion: "/menu/ai-suggestion",
  MenuDetail: "/menu/:itemId",

  CustomerMenu: "/customer/menu/:restaurantId/:branchId",
  CustomerMenuDetail: "/customer/menu/:restaurantId/:branchId/item/:itemId",

  NotFound: "*",
};

export default URL;
