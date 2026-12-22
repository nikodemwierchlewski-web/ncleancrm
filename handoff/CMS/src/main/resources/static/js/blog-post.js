let currentImages = [];
let currentImageIndex = 0;
function navLinkChoice() {
  const timeOut = setTimeout(navCloseClick, 500);
}
function navCloseClick() {
  let offCanvaNavbarButtonClose = document.getElementById("navbarOffcanvaCloseButton");
  offCanvaNavbarButtonClose.click();
}
function openModalWithImage(index) {
    currentImageIndex = index;
    const myModal = new bootstrap.Modal(document.getElementById("myModal"));
    renderSlide();
    myModal.show();
};
function renderSlide() {
    const content = document.getElementById("modalDynamicContent");
    const numberText = document.querySelector(".numberText");
    if (currentImages.length > 0) {
        content.innerHTML = `<img src="${currentImages[currentImageIndex]}"
                 class="d-block w-100 animate__animated animate__fadeIn"
                 alt="Zdjęcie realizacji NCLEAN" style="max-height: 80vh; object-fit: contain;">`;
        numberText.innerText = `${currentImageIndex + 1} / ${currentImages.length}`;
    }
};
function changeSlide(direction) {
    currentImageIndex += direction;
    if (currentImageIndex >= currentImages.length) currentImageIndex = 0;
    if (currentImageIndex < 0) currentImageIndex = currentImages.length - 1;
    renderSlide();
};
function fillImagesArray() {
    const images = document.querySelectorAll(".gallery-thumb-wrapper img");
    currentImages = Array.from(images).map((img) => img.dataset.full || img.src);
};
document.addEventListener("DOMContentLoaded", function () {
  let navOffcanvas = document.getElementById("offcanvasExample");
  let bsNavOffcanvas = new bootstrap.Offcanvas(navOffcanvas);
  fillImagesArray();

  document.getElementById("openNavOffcanvas").addEventListener("click", function(e) {
    e.preventDefault();
    e.stopPropagation();
    bsNavOffcanvas.toggle();
  });

});